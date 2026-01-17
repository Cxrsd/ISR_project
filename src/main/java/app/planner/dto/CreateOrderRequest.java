package app.planner.dto;

import java.time.LocalTime;

public record CreateOrderRequest(
        String address,
        String clientNote,
        String clientName,
        String clientPhone,
        LocalTime preferredTimeFrom,
        LocalTime preferredTimeTo
) {}
