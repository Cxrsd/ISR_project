package app.planner.service;

import app.planner.config.YandexCloudS3Properties;
import app.planner.dto.FileMetadataDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@ConditionalOnProperty(prefix = "yandex.cloud.s3", name = "enabled", havingValue = "true")
public class StorageService {

    private static final String USER_PREFIX = "user-1/images/";
    // Логгер нужен для быстрого диагностирования проблем с интеграцией S3.
    private static final Logger log = LoggerFactory.getLogger(StorageService.class);

    // Вайтлист миме
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
        // Images
        "image/jpeg", "image/jpg", "image/png", "image/gif", "image/webp",
        "image/bmp", "image/svg+xml",
        // Videos
        "video/mp4", "video/mpeg", "video/quicktime", "video/x-msvideo",
        "video/x-matroska", "video/webm"
    );

    // Вайтлист расширений
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
        // Images
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg",
        // Videos
        "mp4", "mpeg", "mpg", "mov", "avi", "mkv", "webm"
    );

    private final S3Client s3Client;
    private final String bucket;
    private final String publicEndpoint;

    public StorageService(S3Client s3Client, YandexCloudS3Properties properties) {
        this.s3Client = s3Client;
        this.bucket = properties.getBucket();
        this.publicEndpoint = trimTrailingSlash(properties.getEndpoint());
    }

    public FileMetadataDto upload(MultipartFile file) {
        return upload(file, bucket);
    }

    public FileMetadataDto upload(MultipartFile file, String bucketName) {
        var originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Не указано имя файла");
        }

        String safeName = sanitizeFilename(originalName);

        var extension = extractExtension(safeName);
        if (extension == null || !ALLOWED_EXTENSIONS.contains(extension)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Неподдерживаемый тип файла. Разрешены: " + String.join(", ", ALLOWED_EXTENSIONS));
        }

        // MIME type
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Неподдерживаемый MIME тип. Разрешены изображения и видео");
        }

        var key = USER_PREFIX + UUID.randomUUID() + "." + extension;
        try (var input = file.getInputStream()) {
            var request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentType(file.getContentType())
                    .contentLength(file.getSize())
                    .build();
            // Передаём точную длину тела, чтобы S3 проверил целостность загруженного контента.
            s3Client.putObject(request, RequestBody.fromInputStream(input, file.getSize()));
        } catch (IOException e) {
            log.error("Failed to upload file to S3", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Ошибка чтения загружаемого файла", e);
        } catch (S3Exception e) {
            log.error("Failed to upload file to S3", e);
            throw translate(e, "Не удалось загрузить файл");
        }
        var now = Instant.now();
        return new FileMetadataDto(key, originalName, key, buildPublicUrl(bucketName, key), file.getSize(), now, now);
    }

    public List<FileMetadataDto> listUserFiles() {
        return listUserFiles(bucket);
    }

    public List<FileMetadataDto> listUserFiles(String bucketName) {
        try {
            var response = s3Client.listObjectsV2(ListObjectsV2Request.builder()
                    .bucket(bucketName)
                    .prefix(USER_PREFIX)
                    .build());
            var objects = response.contents();
            if (objects == null || objects.isEmpty()) {
                return List.of();
            }
            return objects.stream()
                    .sorted(Comparator.comparing(software.amazon.awssdk.services.s3.model.S3Object::lastModified).reversed())
                    .map(obj -> {
                        var lastModified = obj.lastModified();
                        return new FileMetadataDto(
                                obj.key(),
                                extractFileName(obj.key()),
                                obj.key(),
                                buildPublicUrl(bucketName, obj.key()),
                                obj.size(),
                                lastModified,
                                lastModified
                        );
                    })
                    .toList();
        } catch (S3Exception e) {
            log.error("Failed to list files from S3", e);
            throw translate(e, "Не удалось получить список файлов");
        }
    }

    public void delete(String key) {
        delete(key, bucket);
    }

    public void delete(String key, String bucketName) {
        if (!key.startsWith(USER_PREFIX)) {
            // Без префикса есть риск удалить чужой объект, поэтому валидируем входные данные.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Некорректный ключ объекта");
        }
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());
        } catch (S3Exception e) {
            log.error("Failed to delete file {} from S3", key, e);
            throw translate(e, "Не удалось удалить файл");
        }
    }

    private String buildPublicUrl(String key) {
        return buildPublicUrl(bucket, key);
    }

    private String buildPublicUrl(String bucketName, String key) {
        return String.format("%s/%s/%s", publicEndpoint, bucketName, key);
    }

    private String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.') + 1;
        if (dot <= 0 || dot >= filename.length()) {
            return null;
        }
        return filename.substring(dot).toLowerCase(Locale.ROOT);
    }

    private String extractFileName(String key) {
        int slash = key.lastIndexOf('/') + 1;
        if (slash <= 0 || slash >= key.length()) {
            return key;
        }
        return key.substring(slash);
    }

    private ResponseStatusException translate(S3Exception e, String fallbackMessage) {
        var errorCode = e.awsErrorDetails() != null ? e.awsErrorDetails().errorCode() : null;
        return switch (errorCode) {
            case "NoSuchBucket" -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Бакет не найден", e);
            case "NoSuchKey" -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Объект не найден", e);
            case "AccessDenied" -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Доступ запрещён", e);
            default -> new ResponseStatusException(HttpStatus.BAD_GATEWAY, fallbackMessage, e);
        };
    }

    private String trimTrailingSlash(String value) {
        if (value.endsWith("/")) {
            return value.substring(0, value.length() - 1);
        }
        return value;
    }


    private String sanitizeFilename(String filename) {
        if (filename == null) return "unnamed";
        return filename.replaceAll("[^a-zA-Z0-9а-яА-ЯёЁ._-]", "_")
                       .replaceAll("\\.\\.", "_")
                       .replaceAll("^\\.", "_");
    }
}
