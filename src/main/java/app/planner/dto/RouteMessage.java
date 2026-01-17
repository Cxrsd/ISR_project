package app.planner.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * Сообщение для асинхронной обработки расчёта маршрута через RabbitMQ
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RouteMessage implements Serializable {

    /**
     * ID плана маршрута в базе данных
     */
    private Long planId;

    /**
     * Список адресов для геокодирования и оптимизации
     */
    private List<String> addresses;

    /**
     * Широта стартовой точки (опционально)
     */
    private Double startLat;

    /**
     * Долгота стартовой точки (опционально)
     */
    private Double startLng;

    /**
     * Адрес стартовой точки (опционально)
     */
    private String startAddress;

    /**
     * Широта конечной точки (опционально)
     */
    private Double endLat;

    /**
     * Долгота конечной точки (опционально)
     */
    private Double endLng;

    /**
     * Адрес конечной точки (опционально)
     */
    private String endAddress;
}
