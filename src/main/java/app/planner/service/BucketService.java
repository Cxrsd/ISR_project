package app.planner.service;

import app.planner.config.YandexCloudS3Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.List;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(prefix = "yandex.cloud.s3", name = "enabled", havingValue = "true")
public class BucketService {

    private static final Logger log = LoggerFactory.getLogger(BucketService.class);

    private final S3Client s3Client;
    private final YandexCloudS3Properties properties;

    public BucketService(S3Client s3Client, YandexCloudS3Properties properties) {
        this.s3Client = s3Client;
        this.properties = properties;
    }

    /**
     * Создаёт новый бакет в Object Storage.
     * @param bucketName имя бакета
     * @return имя созданного бакета
     */
    public String createBucket(String bucketName) {
        if (bucketName == null || bucketName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Имя бакета не может быть пустым");
        }

        // Валидация имени бакета (S3 требует DNS-совместимые имена)
        if (!isValidBucketName(bucketName)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Некорректное имя бакета. Используйте только строчные буквы, цифры и дефис. Длина: 3-63 символа.");
        }

        try {
            CreateBucketRequest request = CreateBucketRequest.builder()
                    .bucket(bucketName)
                    .build();

            s3Client.createBucket(request);
            log.info("Bucket created successfully: {}", bucketName);
            return bucketName;
        } catch (BucketAlreadyExistsException e) {
            log.warn("Bucket already exists: {}", bucketName);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Бакет с таким именем уже существует", e);
        } catch (BucketAlreadyOwnedByYouException e) {
            log.warn("Bucket already owned: {}", bucketName);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Вы уже владеете бакетом с таким именем", e);
        } catch (S3Exception e) {
            log.error("Failed to create bucket: {}", bucketName, e);
            throw translateS3Exception(e, "Не удалось создать бакет");
        }
    }

    /**
     * Возвращает список всех бакетов в Object Storage.
     * @return список имён бакетов
     */
    public List<String> listBuckets() {
        try {
            ListBucketsRequest request = ListBucketsRequest.builder().build();
            ListBucketsResponse response = s3Client.listBuckets(request);

            return response.buckets().stream()
                    .map(Bucket::name)
                    .collect(Collectors.toList());
        } catch (S3Exception e) {
            log.error("Failed to list buckets", e);
            throw translateS3Exception(e, "Не удалось получить список бакетов");
        }
    }

    /**
     * Удаляет бакет из Object Storage.
     * бакет должен быть пустым, иначе операция завершится ошибкой.
     * @param bucketName имя бакета
     */
    public void deleteBucket(String bucketName) {
        if (bucketName == null || bucketName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Имя бакета не может быть пустым");
        }

        // Защита: не удаляем дефолтный бакет из конфига
        if (bucketName.equals(properties.getBucket())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Нельзя удалить основной бакет из конфигурации");
        }

        try {
            DeleteBucketRequest request = DeleteBucketRequest.builder()
                    .bucket(bucketName)
                    .build();

            s3Client.deleteBucket(request);
            log.info("Bucket deleted successfully: {}", bucketName);
        } catch (NoSuchBucketException e) {
            log.warn("Bucket not found: {}", bucketName);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Бакет не найден", e);
        } catch (S3Exception e) {
            // Если бакет не пустой, S3 вернёт ошибку
            if (e.awsErrorDetails() != null && "BucketNotEmpty".equals(e.awsErrorDetails().errorCode())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Бакет не пустой. Удалите все файлы перед удалением бакета", e);
            }
            log.error("Failed to delete bucket: {}", bucketName, e);
            throw translateS3Exception(e, "Не удалось удалить бакет");
        }
    }

    /**
     * Проверяет, существует ли бакет.
     * @param bucketName имя бакета
     * @return true если бакет существует
     */
    public boolean bucketExists(String bucketName) {
        try {
            HeadBucketRequest request = HeadBucketRequest.builder()
                    .bucket(bucketName)
                    .build();
            s3Client.headBucket(request);
            return true;
        } catch (NoSuchBucketException e) {
            return false;
        } catch (S3Exception e) {
            log.warn("Error checking bucket existence: {}", bucketName, e);
            return false;
        }
    }

    /**
     * Валидация имени бакета согласно требованиям S3.
     */
    private boolean isValidBucketName(String name) {
        if (name.length() < 3 || name.length() > 63) {
            return false;
        }
        // Только строчные буквы, цифры, дефисы и точки
        // Не начинается и не заканчивается дефисом
        return name.matches("^[a-z0-9][a-z0-9.-]*[a-z0-9]$");
    }

    /**
     * Преобразует S3Exception в понятное ResponseStatusException.
     */
    private ResponseStatusException translateS3Exception(S3Exception e, String fallbackMessage) {
        var errorCode = e.awsErrorDetails() != null ? e.awsErrorDetails().errorCode() : null;
        return switch (errorCode) {
            case "NoSuchBucket" -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Бакет не найден", e);
            case "AccessDenied" -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Доступ запрещён", e);
            case "InvalidBucketName" -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Некорректное имя бакета", e);
            default -> new ResponseStatusException(HttpStatus.BAD_GATEWAY, fallbackMessage, e);
        };
    }
}
