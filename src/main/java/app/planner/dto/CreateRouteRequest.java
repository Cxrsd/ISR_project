package app.planner.dto;

import java.util.List;

public record CreateRouteRequest(
        List<Long> orderIds,
        Long executorId,
        Double startLat,
        Double startLng
) {}
