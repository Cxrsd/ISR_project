package app.planner.service;

import app.planner.domain.*;
import app.planner.dto.*;
import app.planner.repo.*;
import app.planner.service.Geocoder;
import app.planner.service.Point;
import app.planner.service.RouteOptimizer;
import app.planner.service.RoutingMatrixClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlanService {
    private final Geocoder geocoder;
    private final RoutingMatrixClient matrixClient;
    private final RouteOptimizer optimizer;
    private final RoutePlanRepo planRepo;
    private final StopRepo stopRepo;
    private final RouteMessageProducer routeMessageProducer;

    @Transactional
    public PlanDto createPlan(CreatePlanRequest req) {
        if (req.addresses() == null || req.addresses().isEmpty())
            throw new IllegalArgumentException("Addresses required");
        var plan = planRepo.save(new RoutePlan());
        // --- стартовая точка: либо координаты, либо адрес (если дан) ---
        Double startLat = req.startLat(), startLng = req.startLng();
        if (startLat == null || startLng == null) {
            if (req.startAddress() != null && !req.startAddress().isBlank()) {
                var sp = geocoder.geocode(req.startAddress())
                        .orElseThrow(() -> new IllegalArgumentException("Не распознан стартовый адрес: " + req.startAddress()));
                startLat = sp.lat(); startLng = sp.lng();
            }
        }
        if (startLat != null && startLng != null) {
            plan.setStartLat(startLat); plan.setStartLng(startLng);
            planRepo.save(plan);
        }

// --- конечная точка: сохраняем в план (учтём при экспорте) ---
        Double endLat = req.endLat(), endLng = req.endLng();
        if ((endLat == null || endLng == null) && req.endAddress() != null && !req.endAddress().isBlank()) {
            var ep = geocoder.geocode(req.endAddress())
                    .orElseThrow(() -> new IllegalArgumentException("Не распознан конечный адрес: " + req.endAddress()));
            endLat = ep.lat(); endLng = ep.lng();
        }
        if (endLat != null && endLng != null) {
            plan.setEndLat(endLat); plan.setEndLng(endLng);
            planRepo.save(plan);
        }

        List<Stop> stops = new ArrayList<>();
        List<String> failedAddresses = new ArrayList<>();
        for (String a : req.addresses()) {
            var pOpt = geocoder.geocode(a);
            if (pOpt.isEmpty()) {
                failedAddresses.add(a);
                System.out.println("WARN: Failed to geocode address: " + a);
                continue;
            }
            var p = pOpt.get();
            var s = new Stop();
            s.setPlan(plan);
            s.setInputAddress(a);
            s.setLat(p.lat());
            s.setLng(p.lng());
            stops.add(stopRepo.save(s));
        }

        if (stops.isEmpty()) {
            throw new IllegalArgumentException("Не удалось распознать ни один адрес. Проверьте правильность адресов.");
        }

        if (!failedAddresses.isEmpty()) {
            System.out.println("WARNING: " + failedAddresses.size() + " addresses failed to geocode: " + failedAddresses);
        }

        boolean useFirstStopAsStart = (plan.getStartLat() == null || plan.getStartLng() == null);
        var allPts = buildPoints(plan.getStartLat(), plan.getStartLng(), stops);
        var m = matrixClient.travelTimeSeconds(allPts);
        // === DEBUG: проверяем матрицу на недостижимые пары ===
        boolean hasInf = false;
        outer1:
        for (int i = 0; i < m.length; i++) {
            for (int j = 0; j < m[i].length; j++) {
                if (!Double.isFinite(m[i][j]) || m[i][j] > 1e12) { hasInf = true; break outer1; }
            }
        }
        if (hasInf) System.out.println("WARN(createPlan): matrix has unreachable pairs; route may degrade");
// === /DEBUG ===
        var order = optimizer.solveOrder(m, 0);
        applyOrder(order, stops, useFirstStopAsStart);

        if (req.startLat()!=null && req.startLng()!=null) {
            plan.setStartLat(req.startLat()); plan.setStartLng(req.startLng());
            planRepo.save(plan);
        }

        List<String> warnings = new ArrayList<>();
        if (!failedAddresses.isEmpty()) {
            warnings.add("Не удалось распознать " + failedAddresses.size() + " адрес(ов): " + String.join(", ", failedAddresses));
        }

        return toDto(plan, stops, warnings);
    }

    @Transactional
    public PlanDto markVisited(long planId, long stopId) {
        return setVisited(planId, stopId, true);
    }

    @Transactional
    public PlanDto setVisited(long planId, long stopId, boolean visited) {
        var plan = planRepo.findById(planId).orElseThrow();
        var stop = stopRepo.findById(stopId).orElseThrow();
        if (!Objects.equals(stop.getPlan().getId(), planId)) throw new IllegalArgumentException("Stop not in plan");
        stop.setVisited(visited);
        stopRepo.save(stop);

        if (visited) {
            var remaining = stopRepo.findByPlanAndVisitedFalseOrderByOrderIndexAsc(plan);
            if (remaining.isEmpty()) return toDto(plan, stopRepo.findByPlan(plan));

            // После отметки визита пересчитываем маршрут от текущего положения стопа.
            var allPts = buildPoints(stop.getLat(), stop.getLng(), remaining);
            var m = matrixClient.travelTimeSeconds(allPts);
            // === DEBUG: проверяем матрицу на недостижимые пары ===
            boolean hasInf2 = false;
            outer2:
            for (int i = 0; i < m.length; i++) {
                for (int j = 0; j < m[i].length; j++) {
                    if (!Double.isFinite(m[i][j]) || m[i][j] > 1e12) { hasInf2 = true; break outer2; }
                }
            }
            if (hasInf2) System.out.println("WARN(markVisited): matrix has unreachable pairs; route may degrade");
// === /DEBUG ===

            var order = optimizer.solveOrder(m, 0);
            applyOrder(order, remaining, false); // стартовая точка задана явно
        }
        return toDto(plan, stopRepo.findByPlan(plan));
    }

    @org.springframework.transaction.annotation.Transactional
    public app.planner.dto.PlanDto recalculateFromHere(long planId, double lat, double lng) {
        var plan = planRepo.findById(planId).orElseThrow();
        var remaining = stopRepo.findByPlanAndVisitedFalseOrderByOrderIndexAsc(plan);
        if (remaining.isEmpty()) return toDto(plan, stopRepo.findByPlan(plan));

        // Формируем матрицу от фактической позиции пользователя, чтобы оптимизатор пересобрал остаток маршрута.
        var allPts = buildPoints(lat, lng, remaining);
        var m = matrixClient.travelTimeSeconds(allPts);
        var order = optimizer.solveOrder(m, 0);
        applyOrder(order, remaining, false); // стартовая точка задана явно
        return toDto(plan, stopRepo.findByPlan(plan));
    }

    @Transactional
    public PlanDto updateStopNotes(long planId, long stopId, String notes) {
        var plan = planRepo.findById(planId).orElseThrow();
        var stop = stopRepo.findById(stopId).orElseThrow();
        if (!Objects.equals(stop.getPlan().getId(), planId)) {
            throw new IllegalArgumentException("Stop not in plan");
        }
        stop.setNotes(notes);
        stopRepo.save(stop);
        return toDto(plan, stopRepo.findByPlan(plan));
    }

    private List<Point> buildPoints(Double startLat, Double startLng, List<Stop> stops) {
        var pts = new ArrayList<Point>();

        // Если явно задана стартовая точка - используем её
        if (startLat != null && startLng != null) {
            pts.add(new Point(startLat, startLng));
            // Добавляем все остановки (не фильтруем по visited, т.к. это создание нового плана)
            for (var s : stops) {
                pts.add(new Point(s.getLat(), s.getLng()));
            }
        } else {
            // Используем первую остановку как старт
            if (stops.isEmpty()) {
                throw new IllegalArgumentException("Cannot build points: stops list is empty");
            }
            // Добавляем ВСЕ остановки включая первую (она будет и стартом, и точкой маршрута)
            for (var s : stops) {
                pts.add(new Point(s.getLat(), s.getLng()));
            }
        }
        return pts;
    }

    private void applyOrder(List<Integer> order, List<Stop> stops, boolean useFirstStopAsStart) {
        // order — это порядок по массиву points
        // Если useFirstStopAsStart=false: points[0]=startPoint(внешний), points[1..N]=stops[0..N-1]
        // Если useFirstStopAsStart=true: points[0..N-1]=stops[0..N-1] (первый stop и есть старт)

        int seq = 0;
        boolean[] assigned = new boolean[stops.size()];

        // Проходим весь order начиная с индекса 1 (пропускаем START который всегда 0 в order)
        for (int k = 1; k < order.size(); k++) {
            int pointIdx = order.get(k);  // индекс в массиве points
            int stopIdx;

            if (useFirstStopAsStart) {
                // points[i] = stops[i], поэтому pointIdx = stopIdx
                stopIdx = pointIdx;
            } else {
                // points[0] = external start, points[i+1] = stops[i]
                stopIdx = pointIdx - 1;
            }

            if (stopIdx >= 0 && stopIdx < stops.size()) {
                stops.get(stopIdx).setOrderIndex(seq++);
                stopRepo.save(stops.get(stopIdx));
                assigned[stopIdx] = true;
            }
        }

        // Назначаем порядок тем, кто не попал (если были проблемы с достижимостью)
        for (int i = 0; i < stops.size(); i++) {
            if (!assigned[i]) {
                stops.get(i).setOrderIndex(seq++);
                stopRepo.save(stops.get(i));
            }
        }
    }

    private PlanDto toDto(RoutePlan plan, List<Stop> stops) {
        return toDto(plan, stops, Collections.emptyList());
    }

    private PlanDto toDto(RoutePlan plan, List<Stop> stops, List<String> warnings) {
        stops.sort(Comparator.comparing(s -> Optional.ofNullable(s.getOrderIndex()).orElse(9999)));
        var items = stops.stream().map(s -> new StopDto(
                s.getId(), s.getInputAddress(), s.getLat(), s.getLng(), s.isVisited(), s.getOrderIndex(), s.getNotes()
        )).toList();
        String status = plan.getStatus() != null ? plan.getStatus().name() : "COMPLETED";
        return new PlanDto(plan.getId(), items, warnings, status, plan.getErrorMessage());
    }

    /**
     * Создаёт план маршрута асинхронно через RabbitMQ.
     * Возвращает план со статусом PENDING, расчёт выполняется в фоне.
     *
     * @param req запрос с адресами и параметрами маршрута
     * @return план со статусом PENDING
     */
    @Transactional
    public PlanDto createPlanAsync(CreatePlanRequest req) {
        if (req.addresses() == null || req.addresses().isEmpty()) {
            throw new IllegalArgumentException("Addresses required");
        }

        // Создаём план со статусом PENDING
        var plan = new RoutePlan();
        plan.setStatus(RoutePlan.RouteStatus.PENDING);
        plan = planRepo.save(plan);

        log.info("Создан план {} для асинхронного расчёта, адресов: {}",
                plan.getId(), req.addresses().size());

        // Отправляем задачу в очередь
        var message = new RouteMessage(
                plan.getId(),
                req.addresses(),
                req.startLat(),
                req.startLng(),
                req.startAddress(),
                req.endLat(),
                req.endLng(),
                req.endAddress()
        );
        routeMessageProducer.sendRouteTask(message);

        return new PlanDto(
                plan.getId(),
                Collections.emptyList(),
                Collections.emptyList(),
                plan.getStatus().name(),
                null
        );
    }

    /**
     * Получает текущий статус плана маршрута
     *
     * @param planId идентификатор плана
     * @return план с текущим статусом и остановками (если расчёт завершён)
     */
    @Transactional(readOnly = true)
    public PlanDto getPlanStatus(long planId) {
        var plan = planRepo.findById(planId)
                .orElseThrow(() -> new IllegalArgumentException("План не найден: " + planId));
        var stops = stopRepo.findByPlan(plan);
        return toDto(plan, stops);
    }
}