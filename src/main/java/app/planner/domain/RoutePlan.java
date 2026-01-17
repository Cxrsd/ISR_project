package app.planner.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity @Getter @Setter @NoArgsConstructor
public class RoutePlan {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String profile = "foot";
    private Double startLat;
    private Double startLng;
    private Double endLat;
    private Double endLng;
    private Instant createdAt = Instant.now();

    /**
     * Статус расчёта маршрута для асинхронной обработки
     */
    @Enumerated(EnumType.STRING)
    private RouteStatus status = RouteStatus.PENDING;

    private String errorMessage;

    public enum RouteStatus {
        PENDING,      // Ожидает обработки
        PROCESSING,   // В процессе расчёта
        COMPLETED,    // Успешно завершён
        FAILED        // Ошибка при расчёте
    }
}