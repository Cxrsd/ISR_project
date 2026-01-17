package app.planner.service;

import app.planner.config.RabbitMQConfig;
import app.planner.domain.RoutePlan;
import app.planner.domain.Stop;
import app.planner.dto.RouteMessage;
import app.planner.repo.RoutePlanRepo;
import app.planner.repo.StopRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Консьюмер для асинхронной обработки задач расчёта маршрутов из RabbitMQ
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RouteMessageConsumer {

    private final Geocoder geocoder;
    private final RoutingMatrixClient matrixClient;
    private final RouteOptimizer optimizer;
    private final RoutePlanRepo planRepo;
    private final StopRepo stopRepo;

    /**
     * Обрабатывает задачи расчёта маршрутов из очереди
     *
     * @param message сообщение с данными для расчёта
     */
    @RabbitListener(queues = RabbitMQConfig.ROUTE_QUEUE)
    @Transactional
    public void processRouteTask(RouteMessage message) {
        log.info("Получена задача расчёта маршрута из очереди: planId={}, addressCount={}",
                message.getPlanId(), message.getAddresses() != null ? message.getAddresses().size() : 0);

        RoutePlan plan = planRepo.findById(message.getPlanId())
                .orElseThrow(() -> new RuntimeException("План маршрута не найден: " + message.getPlanId()));

        try {
            // Обновляем статус на PROCESSING
            plan.setStatus(RoutePlan.RouteStatus.PROCESSING);
            planRepo.save(plan);

            log.info("Начало расчёта маршрута для плана: {}", message.getPlanId());

            // Обрабатываем стартовую точку
            Double startLat = message.getStartLat();
            Double startLng = message.getStartLng();
            if (startLat == null || startLng == null) {
                if (message.getStartAddress() != null && !message.getStartAddress().isBlank()) {
                    var sp = geocoder.geocode(message.getStartAddress())
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "Не распознан стартовый адрес: " + message.getStartAddress()));
                    startLat = sp.lat();
                    startLng = sp.lng();
                }
            }
            if (startLat != null && startLng != null) {
                plan.setStartLat(startLat);
                plan.setStartLng(startLng);
                planRepo.save(plan);
            }

            // Обрабатываем конечную точку
            Double endLat = message.getEndLat();
            Double endLng = message.getEndLng();
            if ((endLat == null || endLng == null) && message.getEndAddress() != null && !message.getEndAddress().isBlank()) {
                var ep = geocoder.geocode(message.getEndAddress())
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Не распознан конечный адрес: " + message.getEndAddress()));
                endLat = ep.lat();
                endLng = ep.lng();
            }
            if (endLat != null && endLng != null) {
                plan.setEndLat(endLat);
                plan.setEndLng(endLng);
                planRepo.save(plan);
            }

            // Геокодируем адреса
            List<Stop> stops = new ArrayList<>();
            List<String> failedAddresses = new ArrayList<>();
            for (String address : message.getAddresses()) {
                var pOpt = geocoder.geocode(address);
                if (pOpt.isEmpty()) {
                    failedAddresses.add(address);
                    log.warn("Не удалось геокодировать адрес: {}", address);
                    continue;
                }
                var p = pOpt.get();
                var stop = new Stop();
                stop.setPlan(plan);
                stop.setInputAddress(address);
                stop.setLat(p.lat());
                stop.setLng(p.lng());
                stops.add(stopRepo.save(stop));
            }

            if (stops.isEmpty()) {
                throw new IllegalArgumentException("Не удалось распознать ни один адрес");
            }

            if (!failedAddresses.isEmpty()) {
                log.warn("Не удалось геокодировать {} адрес(ов): {}", failedAddresses.size(), failedAddresses);
            }

            // Строим матрицу расстояний и оптимизируем маршрут
            boolean useFirstStopAsStart = (plan.getStartLat() == null || plan.getStartLng() == null);
            var allPts = buildPoints(plan.getStartLat(), plan.getStartLng(), stops);
            var matrix = matrixClient.travelTimeSeconds(allPts);

            // Проверяем матрицу на недостижимые пары
            checkMatrixForUnreachable(matrix);

            var order = optimizer.solveOrder(matrix, 0);
            applyOrder(order, stops, useFirstStopAsStart);

            // Обновляем статус на COMPLETED
            plan.setStatus(RoutePlan.RouteStatus.COMPLETED);
            plan.setErrorMessage(null);
            planRepo.save(plan);

            log.info("Расчёт маршрута успешно завершён для плана: {}", message.getPlanId());

        } catch (Exception e) {
            log.error("Ошибка при расчёте маршрута для плана: {}", message.getPlanId(), e);

            plan.setStatus(RoutePlan.RouteStatus.FAILED);
            plan.setErrorMessage(e.getMessage());
            planRepo.save(plan);
        }
    }

    private List<Point> buildPoints(Double startLat, Double startLng, List<Stop> stops) {
        var pts = new ArrayList<Point>();
        if (startLat != null && startLng != null) {
            pts.add(new Point(startLat, startLng));
            for (var s : stops) {
                pts.add(new Point(s.getLat(), s.getLng()));
            }
        } else {
            if (stops.isEmpty()) {
                throw new IllegalArgumentException("Cannot build points: stops list is empty");
            }
            for (var s : stops) {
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
            int stopIdx;

            if (useFirstStopAsStart) {
                stopIdx = pointIdx;
            } else {
                stopIdx = pointIdx - 1;
            }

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

    private void checkMatrixForUnreachable(double[][] matrix) {
        for (double[] row : matrix) {
            for (double val : row) {
                if (!Double.isFinite(val) || val > 1e12) {
                    log.warn("Матрица содержит недостижимые пары; маршрут может быть неоптимальным");
                    return;
                }
            }
        }
    }
}
