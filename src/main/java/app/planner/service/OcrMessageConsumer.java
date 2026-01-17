package app.planner.service;

import app.planner.config.RabbitMQConfig;
import app.planner.domain.OcrResult;
import app.planner.dto.OcrMessage;
import app.planner.repo.OcrResultRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Консьюмер для асинхронной обработки OCR-задач из RabbitMQ
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = {"yandex.vision.enabled", "yandex.cloud.s3.enabled"}, havingValue = "true")
public class OcrMessageConsumer {

    private final VisionOcrService visionOcrService;
    private final OcrResultRepo ocrResultRepo;

    /**
     * Обрабатывает OCR-задачи из очереди
     *
     * @param message сообщение с данными для OCR
     */
    @RabbitListener(queues = RabbitMQConfig.OCR_QUEUE)
    @Transactional
    public void processOcrTask(OcrMessage message) {
        log.info("Получена OCR-задача из очереди: bucket={}, fileKey={}, ocrResultId={}",
                message.getBucketName(), message.getFileKey(), message.getOcrResultId());

        OcrResult result = ocrResultRepo.findById(message.getOcrResultId())
                .orElseThrow(() -> new RuntimeException("OCR результат не найден: " + message.getOcrResultId()));

        try {
            // Обновляем статус на PROCESSING
            result.setStatus(OcrResult.OcrStatus.PROCESSING);
            ocrResultRepo.save(result);

            log.info("Начало обработки OCR для файла: {} в бакете: {}",
                    message.getFileKey(), message.getBucketName());

            // Вызываем Yandex Vision API для распознавания текста
            VisionOcrResult ocrResult = visionOcrService.extractText(
                    message.getBucketName(),
                    message.getFileKey()
            );

            // Сохраняем результат в базу данных
            result.setExtractedText(ocrResult.getExtractedText());
            result.setBoundingBoxData(ocrResult.getBoundingBoxDataJson());
            result.setStatus(OcrResult.OcrStatus.COMPLETED);
            result.setErrorMessage(null);
            ocrResultRepo.save(result);

            log.info("OCR-обработка успешно завершена для файла: {}", message.getFileKey());

        } catch (Exception e) {
            log.error("Ошибка при обработке OCR-задачи для файла: {}", message.getFileKey(), e);

            // Сохраняем информацию об ошибке
            result.setStatus(OcrResult.OcrStatus.FAILED);
            result.setErrorMessage(e.getMessage());
            ocrResultRepo.save(result);

            // Не пробрасываем исключение, чтобы сообщение не вернулось в очередь
            // В теории здесь можно было бы настроить retry logic или DLQ
        }
    }
}
