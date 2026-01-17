package app.planner.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Сообщение для асинхронной обработки OCR через RabbitMQ
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OcrMessage implements Serializable {

    private String bucketName;
    private String fileKey;
    private Long ocrResultId;
}
