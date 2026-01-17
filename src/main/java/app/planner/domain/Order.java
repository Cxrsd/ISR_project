package app.planner.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.time.LocalTime;

@Entity
@Table(name = "orders")
@Getter @Setter @NoArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String address;

    private Double lat;
    private Double lng;

    @Column(length = 2000)
    private String clientNote;

    private LocalTime preferredTimeFrom;
    private LocalTime preferredTimeTo;

    private String clientName;
    private String clientPhone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status = OrderStatus.NEW;

    private Long executorId;

    @ManyToOne(fetch = FetchType.LAZY)
    private RoutePlan routePlan;

    @OneToOne(fetch = FetchType.LAZY)
    private Stop stop;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant assignedAt;
    private Instant startedAt;
    private Instant completedAt;

    @Column(length = 1000)
    private String dispatcherNote;

    @Column(length = 1000)
    private String executorNote;

    public enum OrderStatus {
        NEW,
        PENDING_DISPATCH,
        ASSIGNED,
        IN_PROGRESS,
        COMPLETED,
        CANCELLED
    }
}
