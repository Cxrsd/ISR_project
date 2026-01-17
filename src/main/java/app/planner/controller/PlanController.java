package app.planner.controller;

import app.planner.dto.*;
import app.planner.service.*;
import app.planner.repo.*;
import app.planner.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * REST контроллер для управления планами маршрутов.
 *
 * Функциональность:
 * - Создание оптимизированных маршрутов
 * - Отметка остановок как посещённых
 * - Динамический пересчёт маршрута
 * - Экспорт в навигационные приложения (Google Maps, Yandex Maps)
 */
@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
public class PlanController {
    private final PlanService planService;
    private final DeepLinkService links;
    private final RoutePlanRepo planRepo;
    private final StopRepo stopRepo;

    /**
     * Создаёт новый план маршрута с оптимизацией остановок (синхронно)
     *
     * @param req запрос с адресами и параметрами маршрута
     * @return созданный план маршрута
     */
    @PostMapping
    public PlanDto create(@RequestBody CreatePlanRequest req) {
        return planService.createPlan(req);
    }

    /**
     * Создаёт план маршрута асинхронно через RabbitMQ.
     * Используется для больших маршрутов, где расчёт может занять много времени.
     * Возвращает план со статусом PENDING. Клиент должен пулингом проверять статус.
     *
     * @param req запрос с адресами и параметрами маршрута
     * @return план со статусом PENDING
     */
    @PostMapping("/async")
    public PlanDto createAsync(@RequestBody CreatePlanRequest req) {
        return planService.createPlanAsync(req);
    }

    /**
     * Получает текущий статус плана маршрута.
     * Используется для проверки готовности асинхронно созданного маршрута.
     *
     * @param id идентификатор плана
     * @return план с текущим статусом и остановками (если расчёт завершён)
     */
    @GetMapping("/{id}/status")
    public PlanDto getStatus(@PathVariable long id) {
        return planService.getPlanStatus(id);
    }

    /**
     * Отмечает остановку как посещённую или непосещённую
     *
     * @param id идентификатор плана
     * @param stopId идентификатор остановки
     * @param request параметры посещения
     * @return обновлённый план
     */
    @PatchMapping("/{id}/stops/{stopId}/visit")
    public PlanDto visit(@PathVariable long id, @PathVariable long stopId,
                        @RequestBody(required = false) VisitRequest request) {
        boolean visited = request != null && request.visited() != null ? request.visited() : true;
        return planService.setVisited(id, stopId, visited);
    }

    /** DTO для параметров посещения остановки */
    public record VisitRequest(Boolean visited) {}

    /**
     * Обновляет заметки для остановки
     *
     * @param id идентификатор плана
     * @param stopId идентификатор остановки
     * @param request заметки
     * @return обновлённый план
     */
    @PatchMapping("/{id}/stops/{stopId}/notes")
    public PlanDto updateNotes(@PathVariable long id, @PathVariable long stopId,
                               @RequestBody NotesRequest request) {
        return planService.updateStopNotes(id, stopId, request.notes());
    }

    /** DTO для обновления заметок остановки */
    public record NotesRequest(String notes) {}

    /**
     * Получает все остановки со всех планов (для страницы управления заметками)
     * Дедуплицирует по координатам: для каждого уникального адреса возвращается только
     * последняя версия (с самым большим ID), объединяя заметки если они есть
     *
     * @return список уникальных остановок
     */
    @GetMapping("/stops")
    public List<StopDto> getAllStops() {
        var allStops = stopRepo.findAll();

        // Группируем по координатам (считаем адреса с одинаковыми координатами дубликатами)
        var uniqueStops = new java.util.LinkedHashMap<String, Stop>();

        // Сортируем по ID (новые сначала), чтобы при дедупликации сохранялись свежие записи
        allStops.stream()
                .sorted(Comparator.comparing(Stop::getId).reversed())
                .forEach(stop -> {
                    if (stop.getLat() != null && stop.getLng() != null) {
                        // Ключ для дедупликации: координаты с точностью до 5 знаков
                        String key = String.format("%.5f,%.5f", stop.getLat(), stop.getLng());

                        // Если адрес уже есть, объединяем заметки
                        if (uniqueStops.containsKey(key)) {
                            var existing = uniqueStops.get(key);
                            // Если у текущей остановки есть заметки, а у существующей нет - используем текущие
                            if (stop.getNotes() != null && !stop.getNotes().isBlank() &&
                                (existing.getNotes() == null || existing.getNotes().isBlank())) {
                                existing.setNotes(stop.getNotes());
                            }
                        } else {
                            uniqueStops.put(key, stop);
                        }
                    }
                });

        return uniqueStops.values().stream()
                .map(s -> new StopDto(s.getId(), s.getInputAddress(), s.getLat(), s.getLng(),
                                      s.isVisited(), s.getOrderIndex(), s.getNotes()))
                .toList();
    }

    /**
     * Обновляет заметки остановки напрямую (без привязки к плану)
     * Используется на странице управления заметками
     *
     * @param stopId идентификатор остановки
     * @param request заметки
     */
    @PatchMapping("/stops/{stopId}/notes")
    public void updateStopNotesDirectly(@PathVariable long stopId,
                                        @RequestBody NotesRequest request) {
        var stop = stopRepo.findById(stopId).orElseThrow();
        stop.setNotes(request.notes());
        stopRepo.save(stop);
    }

    /**
     * Удаляет остановку
     *
     * @param stopId идентификатор остановки
     */
    @DeleteMapping("/stops/{stopId}")
    public void deleteStop(@PathVariable long stopId) {
        stopRepo.deleteById(stopId);
    }

    /**
     * Пересчитывает маршрут от текущей GPS-позиции
     *
     * @param id идентификатор плана
     * @param lat широта текущей позиции
     * @param lng долгота текущей позиции
     * @return обновлённый план маршрута
     */
    @PatchMapping("/{id}/recalc")
    public app.planner.dto.PlanDto recalcFromHere(
            @PathVariable long id,
            @RequestParam("lat") double lat,
            @RequestParam("lng") double lng
    ) {
        return planService.recalculateFromHere(id, lat, lng);
    }

    /**
     * Экспортирует маршрут для навигационных приложений
     *
     * @param id идентификатор плана
     * @param nav тип навигации (google или yandex)
     * @return ссылка для открытия в навигационном приложении
     */
    @GetMapping("/{id}/export")
    public ExportUrlDto export(@PathVariable long id, @RequestParam String nav) {
        var plan = planRepo.findById(id).orElseThrow();
        var stops = stopRepo.findByPlanAndVisitedFalseOrderByOrderIndexAsc(plan);
        if (stops.isEmpty()) stops = stopRepo.findByPlan(plan);
        stops.sort(Comparator.comparing(s -> Optional.ofNullable(s.getOrderIndex()).orElse(9999)));
        var pts = new java.util.ArrayList<>(stops.stream()
                .map(s -> new Point(s.getLat(), s.getLng()))
                .toList());
        if (plan.getEndLat() != null && plan.getEndLng() != null) {
            Point endPoint = new Point(plan.getEndLat(), plan.getEndLng());
            boolean alreadyInStops = pts.stream()
                .anyMatch(p -> Math.abs(p.lat() - endPoint.lat()) < 0.0001 &&
                              Math.abs(p.lng() - endPoint.lng()) < 0.0001);
            if (!alreadyInStops) {
                pts.add(endPoint);
            }
        }
        Point origin = (plan.getStartLat()!=null && plan.getStartLng()!=null) ? new Point(plan.getStartLat(), plan.getStartLng()) : null;
        return switch (nav) {
            case "google" -> new ExportUrlDto(links.googleUrl(origin, pts));
            case "yandex" -> new ExportUrlDto(links.yandexUrl(origin, pts));
            default -> throw new IllegalArgumentException("nav must be google|yandex");
        };
    }
}