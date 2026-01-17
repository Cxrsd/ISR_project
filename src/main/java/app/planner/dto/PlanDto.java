package app.planner.dto;

import java.util.List;

public record PlanDto(
    Long id,
    List<StopDto> stops,
    List<String> warnings,
    String status,
    String errorMessage
) {
    // Конструктор для обратной совместимости (без статуса)
    public PlanDto(Long id, List<StopDto> stops, List<String> warnings) {
        this(id, stops, warnings, "COMPLETED", null);
    }
}