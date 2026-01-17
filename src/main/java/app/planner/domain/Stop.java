package app.planner.domain;

import jakarta.persistence.*;
import lombok.*;

@Entity @Getter @Setter @NoArgsConstructor
public class Stop {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private RoutePlan plan;

    private String inputAddress;
    private Double lat;
    private Double lng;
    private boolean visited = false;
    private Integer orderIndex; // 0..N-1 теор

    @Column(length = 2000)
    private String notes; // дополнительная информация об адресе (клиент, особенности и т.д.)
}
