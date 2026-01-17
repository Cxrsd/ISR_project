package app.planner.controller;

import app.planner.dto.FileMetadataDto;
import app.planner.service.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@ConditionalOnProperty(prefix = "yandex.cloud.s3", name = "enabled", havingValue = "true")
@RequestMapping("/api/files")
public class FileController {

    private static final Logger log = LoggerFactory.getLogger(FileController.class);
    private final StorageService storageService;

    public FileController(StorageService storageService) {
        this.storageService = storageService;
    }

    /**
     * Загружает файл в дефолтный бакет.
     * POST /api/files
     */
    @PostMapping
    public ResponseEntity<FileMetadataDto> upload(@RequestParam("file") MultipartFile file) {
        var metadata = storageService.upload(file);
        return ResponseEntity.status(HttpStatus.CREATED).body(metadata);
    }

    /**
     * Список файлов из дефолтного бакета.
     * GET /api/files
     */
    @GetMapping
    public List<FileMetadataDto> list() {
        return storageService.listUserFiles();
    }

    /**
     * Удаляет файл из дефолтного бакета.
     * DELETE /api/files/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") String id) {
        storageService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Загружает файл в указанный бакет.
     * POST /api/buckets/{bucketName}/files
     */
    @PostMapping("/buckets/{bucketName}")
    public ResponseEntity<FileMetadataDto> uploadToBucket(
            @PathVariable("bucketName") String bucketName,
            @RequestParam("file") MultipartFile file) {
        var metadata = storageService.upload(file, bucketName);
        return ResponseEntity.status(HttpStatus.CREATED).body(metadata);
    }

    /**
     * Список файлов из указанного бакета.
     * GET /api/buckets/{bucketName}/files
     */
    @GetMapping("/buckets/{bucketName}")
    public List<FileMetadataDto> listFromBucket(@PathVariable("bucketName") String bucketName) {
        log.info("LIST request: bucketName={}", bucketName);
        return storageService.listUserFiles(bucketName);
    }

    /**
     * Удаляет файл из указанного бакета.
     * DELETE /api/files/buckets/{bucketName}?fileKey={fileKey}
     * File key can contain slashes (e.g., user-1/images/file.jpg)
     */
    @DeleteMapping("/buckets/{bucketName}")
    public ResponseEntity<Void> deleteFromBucket(
            @PathVariable("bucketName") String bucketName,
            @RequestParam("fileKey") String fileKey) {
        try {
            log.info("DELETE - bucketName: {}, fileKey: {}", bucketName, fileKey);
            storageService.delete(fileKey, bucketName);
            log.info("DELETE successful");
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            log.error("DELETE failed", e);
            throw e;
        }
    }
}
