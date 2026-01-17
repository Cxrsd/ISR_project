package app.planner.dto;

public record AssignOrderRequest(
        Long executorId,
        String dispatcherNote
) {}
