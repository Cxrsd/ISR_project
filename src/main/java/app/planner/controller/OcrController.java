package app.planner.controller;

import app.planner.domain.OcrResult;
import app.planner.dto.OcrMessage;
import app.planner.dto.OcrResultDto;
import app.planner.dto.UpdateOcrTextRequest;
import app.planner.service.OcrMessageProducer;
import app.planner.service.OcrStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST контроллер для асинхронного OCR распознавания текста на изображениях.
 * Использует RabbitMQ для обработки задач в фоновом режиме.
 */
@RestController
@ConditionalOnProperty(name = {"yandex.vision.enabled", "yandex.cloud.s3.enabled"}, havingValue = "true")
@RequestMapping("/api/ocr")
public class OcrController {

    private static final Logger log = LoggerFactory.getLogger(OcrController.class);
    private final OcrStorageService ocrStorageService;
    private final OcrMessageProducer ocrMessageProducer;

    public OcrController(OcrStorageService ocrStorageService, OcrMessageProducer ocrMessageProducer) {
        this.ocrStorageService = ocrStorageService;
        this.ocrMessageProducer = ocrMessageProducer;
    }

    /**
     * Запускает OCR распознавание текста из изображения (дефолтный бакет).
     * POST /api/ocr/files/{fileKey}
     *
     * @param fileKey ключ файла в S3
     * @return результат распознавания
     */
    @PostMapping("/files/{fileKey}")
    public ResponseEntity<OcrResultDto> extractText(@PathVariable("fileKey") String fileKey) {
        // Для обратной совместимости используем первый путь без указания бакета
        // В этом случае нужно получить дефолтный бакет из конфигурации
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Используйте эндпоинт /api/ocr/buckets/{bucketName}/files/{fileKey}");
    }

    /**
     * Запускает асинхронное OCR распознавание текста из изображения в указанном бакете.
     * POST /api/ocr/buckets/{bucketName}/ocr-files?fileKey={fileKey}
     *
     * Создаёт задачу OCR и отправляет её в очередь RabbitMQ для обработки.
     * Возвращает результат со статусом PENDING, клиент должен опросить статус через GET.
     *
     * @param bucketName имя бакета
     * @param fileKey ключ файла в S3 (может содержать слэши, например user-1/images/file.jpg)
     * @return результат со статусом PENDING (обработка будет выполнена асинхронно)
     */
    @PostMapping("/buckets/{bucketName}/ocr-files")
    public ResponseEntity<OcrResultDto> extractTextFromBucket(
            @PathVariable("bucketName") String bucketName,
            @RequestParam("fileKey") String fileKey
    ) {
        try {
            log.info("OCR POST (async) - bucketName: {}, fileKey: {}", bucketName, fileKey);

            // Создаём запись в БД со статусом PENDING
            OcrResult result = ocrStorageService.createPendingOcrTask(fileKey, bucketName);

            // Если уже обработано, возвращаем сразу
            if (result.getStatus() == OcrResult.OcrStatus.COMPLETED) {
                log.info("OCR-результат уже существует для файла: {}", fileKey);
                String displayText = ocrStorageService.getDisplayText(result);
                OcrResultDto dto = OcrResultDto.from(result, displayText);
                return ResponseEntity.ok(dto);
            }

            // Отправляем задачу в очередь RabbitMQ
            OcrMessage message = new OcrMessage(bucketName, fileKey, result.getId());
            ocrMessageProducer.sendOcrTask(message);

            log.info("OCR-задача отправлена в очередь, ID: {}", result.getId());

            // Возвращаем результат со статусом PENDING
            String displayText = ocrStorageService.getDisplayText(result);
            OcrResultDto dto = OcrResultDto.from(result, displayText);
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(dto);

        } catch (Exception e) {
            log.error("OCR POST failed", e);
            throw e;
        }
    }

    /**
     * Получает результат OCR для файла.
     * GET /api/ocr/buckets/{bucketName}/ocr-files?fileKey={fileKey}
     *
     * @param bucketName имя бакета
     * @param fileKey ключ файла (может содержать слэши)
     * @return результат OCR или 404
     */
    @GetMapping("/buckets/{bucketName}/ocr-files")
    public ResponseEntity<OcrResultDto> getOcrResult(
            @PathVariable("bucketName") String bucketName,
            @RequestParam("fileKey") String fileKey
    ) {
        log.info("OCR GET - bucketName: {}, fileKey: {}", bucketName, fileKey);
        OcrResult result = ocrStorageService.getOcrResult(fileKey, bucketName)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Результат OCR не найден для файла: " + fileKey));

        String displayText = ocrStorageService.getDisplayText(result);
        OcrResultDto dto = OcrResultDto.from(result, displayText);
        return ResponseEntity.ok(dto);
    }

    /**
     * Обновляет отредактированный текст OCR.
     * PUT /api/ocr/buckets/{bucketName}/ocr-files?fileKey={fileKey}
     *
     * @param bucketName имя бакета
     * @param fileKey ключ файла (может содержать слэши)
     * @param request запрос с новым текстом
     * @return обновлённый результат
     */
    @PutMapping("/buckets/{bucketName}/ocr-files")
    public ResponseEntity<OcrResultDto> updateEditedText(
            @PathVariable("bucketName") String bucketName,
            @RequestParam("fileKey") String fileKey,
            @RequestBody UpdateOcrTextRequest request
    ) {
        log.info("OCR PUT - bucketName: {}, fileKey: {}", bucketName, fileKey);
        OcrResult result = ocrStorageService.updateEditedText(fileKey, bucketName, request.text());
        String displayText = ocrStorageService.getDisplayText(result);
        OcrResultDto dto = OcrResultDto.from(result, displayText);
        return ResponseEntity.ok(dto);
    }

    /**
     * Проверяет, есть ли результат OCR для файла.
     * GET /api/ocr/buckets/{bucketName}/check-exists?fileKey={fileKey}
     *
     * @param bucketName имя бакета
     * @param fileKey ключ файла (может содержать слэши)
     * @return {"exists": true/false, "status": "COMPLETED", ...}
     */
    @GetMapping("/buckets/{bucketName}/check-exists")
    public ResponseEntity<java.util.Map<String, Object>> checkOcrExists(
            @PathVariable("bucketName") String bucketName,
            @RequestParam("fileKey") String fileKey
    ) {
        log.info("OCR EXISTS request: bucketName={}, fileKey={}", bucketName, fileKey);
        var ocrResult = ocrStorageService.getOcrResult(fileKey, bucketName);
        if (ocrResult.isEmpty()) {
            return ResponseEntity.ok(java.util.Map.of("exists", false));
        }

        OcrResult result = ocrResult.get();
        return ResponseEntity.ok(java.util.Map.of(
                "exists", true,
                "status", result.getStatus().name(),
                "hasText", result.getExtractedText() != null && !result.getExtractedText().isBlank()
        ));
    }

    /**
     * Удаляет результат OCR для файла.
     * DELETE /api/ocr/buckets/{bucketName}/ocr-files?fileKey={fileKey}
     *
     * @param bucketName имя бакета
     * @param fileKey ключ файла (может содержать слэши)
     * @return 204 No Content
     */
    @DeleteMapping("/buckets/{bucketName}/ocr-files")
    public ResponseEntity<Void> deleteOcrResult(
            @PathVariable("bucketName") String bucketName,
            @RequestParam("fileKey") String fileKey
    ) {
        log.info("OCR DELETE - bucketName: {}, fileKey: {}", bucketName, fileKey);
        ocrStorageService.deleteOcrResult(fileKey, bucketName);
        return ResponseEntity.noContent().build();
    }
}
