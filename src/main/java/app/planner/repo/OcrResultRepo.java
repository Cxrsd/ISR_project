package app.planner.repo;

import app.planner.domain.OcrResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OcrResultRepo extends JpaRepository<OcrResult, Long> {

    /**
     * Находит результат OCR по ключу файла.
     */
    Optional<OcrResult> findByFileKey(String fileKey);

    /**
     * Находит результат OCR по ключу файла и имени бакета.
     */
    Optional<OcrResult> findByFileKeyAndBucketName(String fileKey, String bucketName);

    /**
     * Проверяет существование результата OCR для файла.
     */
    boolean existsByFileKey(String fileKey);

    /**
     * Проверяет существование результата OCR для файла в конкретном бакете.
     */
    boolean existsByFileKeyAndBucketName(String fileKey, String bucketName);

    /**
     * Удаляет результат OCR по ключу файла.
     */
    void deleteByFileKey(String fileKey);

    /**
     * Удаляет результат OCR по ключу файла и имени бакета.
     */
    void deleteByFileKeyAndBucketName(String fileKey, String bucketName);
}
