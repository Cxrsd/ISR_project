package app.planner.service;

import app.planner.config.RabbitMQConfig;
import app.planner.domain.Order;
import app.planner.domain.Order.OrderStatus;
import app.planner.domain.RoutePlan;
import app.planner.domain.Stop;
import app.planner.dto.OrderMessage;
import app.planner.dto.OrderMessage.EventType;
import app.planner.dto.PlanDto;
import app.planner.dto.StopDto;
import app.planner.repo.OrderRepo;
import app.planner.repo.RoutePlanRepo;
import app.planner.repo.StopRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepo orderRepo;
    private final RabbitTemplate rabbitTemplate;
    private final Geocoder geocoder;
    private final RoutePlanRepo planRepo;
    private final StopRepo stopRepo;
    private final RoutingMatrixClient matrixClient;
    private final RouteOptimizer optimizer;

    // Клиент

    @Transactional
    public Order createOrder(String address, String clientNote, String clientName,
                             String clientPhone, LocalTime timeFrom, LocalTime timeTo) {
        Order order = new Order();
        order.setAddress(address);
        order.setClientNote(clientNote);
        order.setClientName(clientName);
        order.setClientPhone(clientPhone);
        order.setPreferredTimeFrom(timeFrom);
        order.setPreferredTimeTo(timeTo);
        order.setStatus(OrderStatus.NEW);
        order.setCreatedAt(Instant.now());

        geocoder.geocode(address).ifPresent(point -> {
            order.setLat(point.lat());
            order.setLng(point.lng());
        });

        Order saved = orderRepo.save(order);
        log.info("Создана заявка #{} от {}", saved.getId(), clientName);

        sendOrderMessage(saved, EventType.CREATED, RabbitMQConfig.ORDER_NEW_ROUTING_KEY);
        sendOrderMessage(saved, EventType.STATUS_CHANGED, RabbitMQConfig.ORDER_STATUS_ROUTING_KEY);

        return saved;
    }

    // Диспетчер

    @Transactional
    public Order assignOrder(Long orderId, Long executorId, String dispatcherNote) {
        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Заявка не найдена: " + orderId));

        if (order.getStatus() != OrderStatus.NEW && order.getStatus() != OrderStatus.PENDING_DISPATCH) {
            throw new IllegalStateException("Заявка уже назначена или обработана");
        }

        String previousStatus = order.getStatus().name();
        order.setStatus(OrderStatus.ASSIGNED);
        order.setExecutorId(executorId);
        order.setDispatcherNote(dispatcherNote);
        order.setAssignedAt(Instant.now());

        Order saved = orderRepo.save(order);
        log.info("Заявка #{} назначена исполнителю {}", orderId, executorId);

        OrderMessage msg = createOrderMessage(saved, EventType.ASSIGNED);
        msg.setPreviousStatus(previousStatus);
        rabbitTemplate.convertAndSend(RabbitMQConfig.ORDER_EXCHANGE,
                RabbitMQConfig.ORDER_ASSIGNED_ROUTING_KEY, msg);

        sendOrderMessage(saved, EventType.STATUS_CHANGED, RabbitMQConfig.ORDER_STATUS_ROUTING_KEY);

        return saved;
    }

    // Исполнитель

    @Transactional
    public Order startOrder(Long orderId, Long executorId) {
        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Заявка не найдена: " + orderId));

        if (!executorId.equals(order.getExecutorId())) {
            throw new IllegalStateException("Заявка назначена другому исполнителю");
        }

        if (order.getStatus() != OrderStatus.ASSIGNED) {
            throw new IllegalStateException("Заявка не в статусе ASSIGNED");
        }

        order.setStatus(OrderStatus.IN_PROGRESS);
        order.setStartedAt(Instant.now());

        Order saved = orderRepo.save(order);
        log.info("Заявка #{} взята в работу", orderId);

        sendOrderMessage(saved, EventType.STARTED, RabbitMQConfig.ORDER_STATUS_ROUTING_KEY);

        return saved;
    }

    @Transactional
    public Order completeOrder(Long orderId, Long executorId, String executorNote) {
        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Заявка не найдена: " + orderId));

        if (!executorId.equals(order.getExecutorId())) {
            throw new IllegalStateException("Заявка назначена другому исполнителю");
        }

        order.setStatus(OrderStatus.COMPLETED);
        order.setCompletedAt(Instant.now());
        order.setExecutorNote(executorNote);

        Order saved = orderRepo.save(order);
        log.info("Заявка #{} завершена", orderId);

        sendOrderMessage(saved, EventType.COMPLETED, RabbitMQConfig.ORDER_STATUS_ROUTING_KEY);

        return saved;
    }

    // Получение данных

    public List<Order> getNewOrders() {
        return orderRepo.findByStatusInOrderByCreatedAtAsc(
                List.of(OrderStatus.NEW, OrderStatus.PENDING_DISPATCH));
    }

    public List<Order> getAssignedOrders(Long executorId) {
        return orderRepo.findByExecutorIdAndStatusOrderByCreatedAtAsc(executorId, OrderStatus.ASSIGNED);
    }

    public List<Order> getInProgressOrders(Long executorId) {
        return orderRepo.findByExecutorIdAndStatusOrderByCreatedAtAsc(executorId, OrderStatus.IN_PROGRESS);
    }

    public List<Order> getExecutorOrders(Long executorId) {
        return orderRepo.findByExecutorIdOrderByCreatedAtDesc(executorId);
    }

    public Optional<Order> getOrder(Long orderId) {
        return orderRepo.findById(orderId);
    }

    public List<Order> getAllOrders() {
        return orderRepo.findAll();
    }

    public OrderStats getStats() {
        return new OrderStats(
                orderRepo.countByStatus(OrderStatus.NEW),
                orderRepo.countByStatus(OrderStatus.ASSIGNED),
                orderRepo.countByStatus(OrderStatus.IN_PROGRESS),
                orderRepo.countByStatus(OrderStatus.COMPLETED)
        );
    }

    // Маршруты

    @Transactional
    public PlanDto createRouteFromOrders(List<Long> orderIds, Long executorId,
                                         Double startLat, Double startLng) {
        if (orderIds == null || orderIds.isEmpty()) {
            throw new IllegalArgumentException("Список заявок пуст");
        }

        List<Order> orders = orderRepo.findAllById(orderIds);
        if (orders.size() != orderIds.size()) {
            throw new IllegalArgumentException("Некоторые заявки не найдены");
        }

        for (Order order : orders) {
            if (!executorId.equals(order.getExecutorId())) {
                throw new IllegalStateException("Заявка #" + order.getId() + " назначена другому исполнителю");
            }
            if (order.getStatus() != OrderStatus.ASSIGNED && order.getStatus() != OrderStatus.IN_PROGRESS) {
                throw new IllegalStateException("Заявка #" + order.getId() + " не в статусе ASSIGNED или IN_PROGRESS");
            }
        }

        RoutePlan plan = new RoutePlan();
        if (startLat != null && startLng != null) {
            plan.setStartLat(startLat);
            plan.setStartLng(startLng);
        }
        plan.setStatus(RoutePlan.RouteStatus.COMPLETED);
        plan = planRepo.save(plan);

        List<Stop> stops = new ArrayList<>();
        for (Order order : orders) {
            Stop stop = new Stop();
            stop.setPlan(plan);
            stop.setInputAddress(order.getAddress());
            stop.setLat(order.getLat());
            stop.setLng(order.getLng());
            stop.setNotes(order.getClientNote());
            stop = stopRepo.save(stop);
            stops.add(stop);

            order.setRoutePlan(plan);
            order.setStop(stop);

            if (order.getStatus() == OrderStatus.ASSIGNED) {
                order.setStatus(OrderStatus.IN_PROGRESS);
                order.setStartedAt(Instant.now());
                sendOrderMessage(order, EventType.STARTED, RabbitMQConfig.ORDER_STATUS_ROUTING_KEY);
            }
            orderRepo.save(order);
        }

        // TSP оптимизация
        if (stops.size() > 1) {
            boolean useFirstStopAsStart = (plan.getStartLat() == null || plan.getStartLng() == null);
            var allPts = buildPoints(plan.getStartLat(), plan.getStartLng(), stops);
            var matrix = matrixClient.travelTimeSeconds(allPts);
            var orderIndices = optimizer.solveOrder(matrix, 0);
            applyOrder(orderIndices, stops, useFirstStopAsStart);
        } else if (!stops.isEmpty()) {
            stops.get(0).setOrderIndex(0);
            stopRepo.save(stops.get(0));
        }

        log.info("Создан маршрут #{} из {} заявок", plan.getId(), orders.size());

        return toDto(plan, stops);
    }

    @Transactional
    public PlanDto addOrderToRoute(Long orderId, Long planId, Long executorId) {
        Order order = orderRepo.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Заявка не найдена: " + orderId));

        if (!executorId.equals(order.getExecutorId())) {
            throw new IllegalStateException("Заявка назначена другому исполнителю");
        }

        RoutePlan plan = planRepo.findById(planId)
                .orElseThrow(() -> new IllegalArgumentException("Маршрут не найден: " + planId));

        Stop stop = new Stop();
        stop.setPlan(plan);
        stop.setInputAddress(order.getAddress());
        stop.setLat(order.getLat());
        stop.setLng(order.getLng());
        stop.setNotes(order.getClientNote());

        List<Stop> existingStops = stopRepo.findByPlanOrderByOrderIndexAsc(plan);
        int maxOrder = existingStops.stream()
                .mapToInt(s -> s.getOrderIndex() != null ? s.getOrderIndex() : 0)
                .max().orElse(-1);
        stop.setOrderIndex(maxOrder + 1);
        stop = stopRepo.save(stop);

        order.setRoutePlan(plan);
        order.setStop(stop);
        if (order.getStatus() == OrderStatus.ASSIGNED) {
            order.setStatus(OrderStatus.IN_PROGRESS);
            order.setStartedAt(Instant.now());
            sendOrderMessage(order, EventType.STARTED, RabbitMQConfig.ORDER_STATUS_ROUTING_KEY);
        }
        orderRepo.save(order);

        log.info("Заявка #{} добавлена к маршруту #{}", orderId, planId);

        existingStops.add(stop);
        return toDto(plan, existingStops);
    }

    private List<Point> buildPoints(Double startLat, Double startLng, List<Stop> stops) {
        var pts = new ArrayList<Point>();
        if (startLat != null && startLng != null) {
            pts.add(new Point(startLat, startLng));
        }
        for (var s : stops) {
            if (s.getLat() != null && s.getLng() != null) {
                pts.add(new Point(s.getLat(), s.getLng()));
            }
        }
        return pts;
    }

    private void applyOrder(List<Integer> order, List<Stop> stops, boolean useFirstStopAsStart) {
        int seq = 0;
        boolean[] assigned = new boolean[stops.size()];

        for (int k = 1; k < order.size(); k++) {
            int pointIdx = order.get(k);
            int stopIdx = useFirstStopAsStart ? pointIdx : pointIdx - 1;

            if (stopIdx >= 0 && stopIdx < stops.size()) {
                stops.get(stopIdx).setOrderIndex(seq++);
                stopRepo.save(stops.get(stopIdx));
                assigned[stopIdx] = true;
            }
        }

        for (int i = 0; i < stops.size(); i++) {
            if (!assigned[i]) {
                stops.get(i).setOrderIndex(seq++);
                stopRepo.save(stops.get(i));
            }
        }
    }

    private PlanDto toDto(RoutePlan plan, List<Stop> stops) {
        stops.sort(Comparator.comparing(s -> Optional.ofNullable(s.getOrderIndex()).orElse(9999)));
        var items = stops.stream().map(s -> new StopDto(
                s.getId(), s.getInputAddress(), s.getLat(), s.getLng(),
                s.isVisited(), s.getOrderIndex(), s.getNotes()
        )).toList();
        String status = plan.getStatus() != null ? plan.getStatus().name() : "COMPLETED";
        return new PlanDto(plan.getId(), items, Collections.emptyList(), status, plan.getErrorMessage());
    }

    // RabbitMQ listeners

    @RabbitListener(queues = RabbitMQConfig.ORDER_NEW_QUEUE)
    public void handleNewOrder(OrderMessage message) {
        log.info("[RabbitMQ] Новая заявка #{}: {}", message.getOrderId(), message.getAddress());
    }

    @RabbitListener(queues = RabbitMQConfig.ORDER_ASSIGNED_QUEUE)
    public void handleAssignedOrder(OrderMessage message) {
        log.info("[RabbitMQ] Заявка #{} назначена исполнителю {}", message.getOrderId(), message.getExecutorId());
    }

    @RabbitListener(queues = RabbitMQConfig.ORDER_STATUS_QUEUE)
    public void handleStatusChange(OrderMessage message) {
        log.info("[RabbitMQ] Статус заявки #{}: {} ({})",
                message.getOrderId(), message.getStatus(), message.getEventType());
    }

    // Helpers

    private void sendOrderMessage(Order order, EventType eventType, String routingKey) {
        OrderMessage msg = createOrderMessage(order, eventType);
        rabbitTemplate.convertAndSend(RabbitMQConfig.ORDER_EXCHANGE, routingKey, msg);
    }

    private OrderMessage createOrderMessage(Order order, EventType eventType) {
        OrderMessage msg = new OrderMessage();
        msg.setOrderId(order.getId());
        msg.setAddress(order.getAddress());
        msg.setClientNote(order.getClientNote());
        msg.setClientName(order.getClientName());
        msg.setStatus(order.getStatus().name());
        msg.setExecutorId(order.getExecutorId());
        msg.setTimestamp(Instant.now());
        msg.setEventType(eventType);
        return msg;
    }

    public record OrderStats(long newCount, long assignedCount, long inProgressCount, long completedCount) {}
}
