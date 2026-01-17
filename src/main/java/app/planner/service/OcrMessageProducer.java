package app.planner.service;

import app.planner.config.RabbitMQConfig;
import app.planner.dto.OcrMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Сервис для отправки OCR-задач в очередь RabbitMQ
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = {"yandex.vision.enabled", "yandex.cloud.s3.enabled"}, havingValue = "true")
public class OcrMessageProducer {

    private final RabbitTemplate rabbitTemplate;

    /**
     * Отправляет задачу на обработку OCR в очередь
     *
     * @param message сообщение с данными для OCR
     */
    public void sendOcrTask(OcrMessage message) {
        log.info("Отправка OCR-задачи в очередь: bucket={}, fileKey={}, ocrResultId={}",
                message.getBucketName(), message.getFileKey(), message.getOcrResultId());

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.OCR_EXCHANGE,
                RabbitMQConfig.OCR_ROUTING_KEY,
                message
        );

        log.info("OCR-задача успешно отправлена в очередь");
    }
}
