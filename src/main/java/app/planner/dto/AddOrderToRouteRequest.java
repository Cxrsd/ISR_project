package app.planner.dto;

public record AddOrderToRouteRequest(
        Long planId,
        Long executorId
) {}
