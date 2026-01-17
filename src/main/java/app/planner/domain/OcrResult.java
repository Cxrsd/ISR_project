package app.planner.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * Результат OCR распознавания текста из изображения.
 */
@Entity
@Table(name = "ocr_results")
@Getter
@Setter
public class OcrResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Ключ файла в S3 (например: "user-1/images/uuid.png")
     */
    @Column(nullable = false, unique = true)
    private String fileKey;

    /**
     * Имя бакета, где хранится файл
     */
    @Column(nullable = false)
    private String bucketName;

    /**
     * Извлечённый текст из изображения (оригинальный результат OCR)
     */
    @Column(columnDefinition = "TEXT")
    private String extractedText;

    /**
     * Отредактированный пользователем текст
     */
    @Column(columnDefinition = "TEXT")
    private String editedText;

    /**
     * Данные о границах обнаруженного текста (bounding boxes) в формате JSON.
     * Содержит координаты для визуализации распознанных областей.
     */
    @Column(columnDefinition = "TEXT")
    private String boundingBoxData;

    /**
     * Время создания записи (первое распознавание)
     */
    @Column(nullable = false)
    private Instant createdAt;

    /**
     * Время последнего обновления (редактирования текста)
     */
    @Column(nullable = false)
    private Instant updatedAt;

    /**
     * Статус обработки
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OcrStatus status = OcrStatus.PENDING;

    /**
     * Сообщение об ошибке, если распознавание не удалось
     */
    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    public OcrResult() {
    }

    public OcrResult(String fileKey, String bucketName) {
        this.fileKey = fileKey;
        this.bucketName = bucketName;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public enum OcrStatus {
        PENDING,    // Ожидает обработки
        PROCESSING, // В процессе распознавания
        COMPLETED,  // Успешно распознан
        FAILED      // Ошибка распознавания
    }
}
