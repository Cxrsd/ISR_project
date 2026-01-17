package app.planner.dto;

import java.time.Instant;

public record FileMetadataDto(
        String id,
        String fileName,
        String storageKey,
        String publicUrl,
        long size,
        Instant lastModified,
        Instant createdAt,
        Boolean hasOcrText
) {
    /**
     * Конструктор для обратной совместимости (без hasOcrText).
     */
    public FileMetadataDto(String id, String fileName, String storageKey, String publicUrl,
                          long size, Instant lastModified, Instant createdAt) {
        this(id, fileName, storageKey, publicUrl, size, lastModified, createdAt, null);
    }
}
