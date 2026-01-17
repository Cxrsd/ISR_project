package app.planner.dto;

import app.planner.domain.OcrResult;

import java.time.Instant;

/**
 * DTO для передачи результатов OCR клиенту.
 */
public record OcrResultDto(
        Long id,
        String fileKey,
        String bucketName,
        String extractedText,
        String editedText,
        String displayText,
        String boundingBoxData,
        OcrResult.OcrStatus status,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt
) {
    public static OcrResultDto from(OcrResult result, String displayText) {
        return new OcrResultDto(
                result.getId(),
                result.getFileKey(),
                result.getBucketName(),
                result.getExtractedText(),
                result.getEditedText(),
                displayText,
                result.getBoundingBoxData(),
                result.getStatus(),
                result.getErrorMessage(),
                result.getCreatedAt(),
                result.getUpdatedAt()
        );
    }
}
