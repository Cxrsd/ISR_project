package app.planner.dto;

import java.util.List;

public record CreatePlanRequest(
        List<String> addresses,
        Double startLat,
        Double startLng,
        String startAddress,
        Double endLat,
        Double endLng,
        String endAddress
) {}
