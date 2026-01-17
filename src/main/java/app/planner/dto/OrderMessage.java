package app.planner.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderMessage implements Serializable {

    private Long orderId;
    private String address;
    private String clientNote;
    private String clientName;
    private String status;
    private String previousStatus;
    private Long executorId;
    private Instant timestamp;
    private EventType eventType;

    public enum EventType {
        CREATED,
        ASSIGNED,
        STARTED,
        COMPLETED,
        CANCELLED,
        STATUS_CHANGED
    }
}
