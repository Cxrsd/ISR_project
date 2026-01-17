package app.planner.service;

import app.planner.domain.OcrResult;
import app.planner.repo.OcrResultRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;

/**
 * Сервис для управления результатами OCR распознавания в базе данных.
 */
@Service
@ConditionalOnProperty(name = {"yandex.vision.enabled", "yandex.cloud.s3.enabled"}, havingValue = "true")
public class OcrStorageService {

    private static final Logger log = LoggerFactory.getLogger(OcrStorageService.class);

    private final OcrResultRepo ocrResultRepo;
    private final VisionOcrService visionOcrService;

    public OcrStorageService(OcrResultRepo ocrResultRepo, VisionOcrService visionOcrService) {
        this.ocrResultRepo = ocrResultRepo;
        this.visionOcrService = visionOcrService;
    }

    /**
     * Создаёт новую задачу OCR со статусом PENDING для асинхронной обработки.
     * Если результат уже существует и завершён, возвращает его.
     *
     * @param fileKey ключ файла в S3
     * @param bucketName имя бакета
     * @return результат OCR со статусом PENDING или COMPLETED
     */
    @Transactional
    public OcrResult createPendingOcrTask(String fileKey, String bucketName) {
        log.info("Создание OCR-задачи для файла: {} в бакете: {}", fileKey, bucketName);

        // Проверяем, не было ли уже распознавания для этого файла
        Optional<OcrResult> existing = ocrResultRepo.findByFileKeyAndBucketName(fileKey, bucketName);
        if (existing.isPresent() && existing.get().getStatus() == OcrResult.OcrStatus.COMPLETED) {
            log.info("OCR-результат уже существует для файла: {}", fileKey);
            return existing.get();
        }

        // Создаём или обновляем запись со статусом PENDING
        OcrResult result = existing.orElse(new OcrResult(fileKey, bucketName));
        result.setStatus(OcrResult.OcrStatus.PENDING);
        result = ocrResultRepo.save(result);

        log.info("OCR-задача создана с ID: {}", result.getId());
        return result;
    }

    /**
     * Запускает процесс OCR распознавания для файла (синхронный метод, оставлен для совместимости).
     * Если результат уже существует, возвращает существующий.
     *
     * @param fileKey ключ файла в S3
     * @param bucketName имя бакета
     * @return результат распознавания
     * @deprecated Используйте createPendingOcrTask + RabbitMQ для асинхронной обработки
     */
    @Deprecated
    @Transactional
    public OcrResult extractText(String fileKey, String bucketName) {
        log.info("Starting OCR extraction for file: {} in bucket: {}", fileKey, bucketName);

        // Проверяем, не было ли уже распознавания для этого файла
        Optional<OcrResult> existing = ocrResultRepo.findByFileKeyAndBucketName(fileKey, bucketName);
        if (existing.isPresent() && existing.get().getStatus() == OcrResult.OcrStatus.COMPLETED) {
            log.info("OCR result already exists for file: {}", fileKey);
            return existing.get();
        }

        // Создаём или обновляем запись
        OcrResult result = existing.orElse(new OcrResult(fileKey, bucketName));
        result.setStatus(OcrResult.OcrStatus.PROCESSING);
        result = ocrResultRepo.save(result);

        try {
            // Вызываем Vision API для распознавания
            VisionOcrResult ocrResult = visionOcrService.extractText(bucketName, fileKey);

            // Сохраняем результат
            result.setExtractedText(ocrResult.getExtractedText());
            result.setBoundingBoxData(ocrResult.getBoundingBoxDataJson());
            result.setStatus(OcrResult.OcrStatus.COMPLETED);
            result.setErrorMessage(null);
            result = ocrResultRepo.save(result);

            log.info("OCR extraction completed successfully for file: {}", fileKey);
            return result;

        } catch (Exception e) {
            log.error("OCR extraction failed for file: {}", fileKey, e);
            result.setStatus(OcrResult.OcrStatus.FAILED);
            result.setErrorMessage(e.getMessage());
            ocrResultRepo.save(result);
            throw e;
        }
    }

    /**
     * Получает результат OCR для файла.
     *
     * @param fileKey ключ файла
     * @param bucketName имя бакета
     * @return результат OCR или пустой Optional
     */
    @Transactional(readOnly = true)
    public Optional<OcrResult> getOcrResult(String fileKey, String bucketName) {
        return ocrResultRepo.findByFileKeyAndBucketName(fileKey, bucketName);
    }

    /**
     * Получает результат OCR для файла (только для дефолтного бакета).
     *
     * @param fileKey ключ файла
     * @return результат OCR или пустой Optional
     */
    @Transactional(readOnly = true)
    public Optional<OcrResult> getOcrResult(String fileKey) {
        return ocrResultRepo.findByFileKey(fileKey);
    }

    /**
     * Обновляет отредактированный текст.
     *
     * @param fileKey ключ файла
     * @param bucketName имя бакета
     * @param editedText новый текст
     * @return обновлённый результат
     */
    @Transactional
    public OcrResult updateEditedText(String fileKey, String bucketName, String editedText) {
        OcrResult result = ocrResultRepo.findByFileKeyAndBucketName(fileKey, bucketName)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Результат OCR не найден для файла: " + fileKey));

        result.setEditedText(editedText);
        result.setUpdatedAt(Instant.now());
        return ocrResultRepo.save(result);
    }

    /**
     * Проверяет, есть ли результат OCR для файла.
     *
     * @param fileKey ключ файла
     * @param bucketName имя бакета
     * @return true если результат существует
     */
    @Transactional(readOnly = true)
    public boolean hasOcrResult(String fileKey, String bucketName) {
        return ocrResultRepo.existsByFileKeyAndBucketName(fileKey, bucketName);
    }

    /**
     * Удаляет результат OCR для файла.
     *
     * @param fileKey ключ файла
     * @param bucketName имя бакета
     */
    @Transactional
    public void deleteOcrResult(String fileKey, String bucketName) {
        ocrResultRepo.deleteByFileKeyAndBucketName(fileKey, bucketName);
        log.info("Deleted OCR result for file: {} in bucket: {}", fileKey, bucketName);
    }

    /**
     * Получает текст для отображения (отредактированный или оригинальный).
     *
     * @param result результат OCR
     * @return текст для отображения
     */
    public String getDisplayText(OcrResult result) {
        if (result.getEditedText() != null && !result.getEditedText().isBlank()) {
            return result.getEditedText();
        }
        return result.getExtractedText();
    }
}
