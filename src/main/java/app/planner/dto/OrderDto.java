package app.planner.dto;

import app.planner.domain.Order;

import java.time.Instant;
import java.time.LocalTime;

public record OrderDto(
        Long id,
        String address,
        Double lat,
        Double lng,
        String clientNote,
        String clientName,
        String clientPhone,
        LocalTime preferredTimeFrom,
        LocalTime preferredTimeTo,
        String status,
        Long executorId,
        String dispatcherNote,
        String executorNote,
        Instant createdAt,
        Instant assignedAt,
        Instant startedAt,
        Instant completedAt
) {
    public static OrderDto fromEntity(Order order) {
        return new OrderDto(
                order.getId(),
                order.getAddress(),
                order.getLat(),
                order.getLng(),
                order.getClientNote(),
                order.getClientName(),
                order.getClientPhone(),
                order.getPreferredTimeFrom(),
                order.getPreferredTimeTo(),
                order.getStatus().name(),
                order.getExecutorId(),
                order.getDispatcherNote(),
                order.getExecutorNote(),
                order.getCreatedAt(),
                order.getAssignedAt(),
                order.getStartedAt(),
                order.getCompletedAt()
        );
    }
}
