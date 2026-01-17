package app.planner.controller;

import app.planner.service.BucketService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST контроллер для управления бакетами в Object Storage.
 * Позволяет создавать новые хранилища, просматривать список и удалять бакеты.
 */
@RestController
@ConditionalOnProperty(prefix = "yandex.cloud.s3", name = "enabled", havingValue = "true")
@RequestMapping("/api/buckets")
public class BucketController {

    private final BucketService bucketService;

    public BucketController(BucketService bucketService) {
        this.bucketService = bucketService;
    }

    /**
     * Создаёт новый бакет (новое хранилище).
     * POST /api/buckets
     * Body: { "name": "my-new-bucket" }
     */
    @PostMapping
    public ResponseEntity<Map<String, String>> createBucket(@RequestBody Map<String, String> request) {
        String bucketName = request.get("name");
        String createdBucket = bucketService.createBucket(bucketName);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of(
                    "name", createdBucket,
                    "message", "Бакет успешно создан"
                ));
    }

    /**
     * Возвращает список всех доступных бакетов.
     * GET /api/buckets
     */
    @GetMapping
    public ResponseEntity<List<String>> listBuckets() {
        List<String> buckets = bucketService.listBuckets();
        return ResponseEntity.ok(buckets);
    }

    /**
     * Удаляет бакет.
     * DELETE /api/buckets/{name}
     * ВНИМАНИЕ: бакет должен быть пустым!
     */
    @DeleteMapping("/{name}")
    public ResponseEntity<Map<String, String>> deleteBucket(@PathVariable("name") String bucketName) {
        bucketService.deleteBucket(bucketName);
        return ResponseEntity.ok(Map.of(
            "message", "Бакет успешно удалён"
        ));
    }

    /**
     * Проверяет существование бакета.
     * GET /api/buckets/{name}/exists
     */
    @GetMapping("/{name}/exists")
    public ResponseEntity<Map<String, Boolean>> bucketExists(@PathVariable("name") String bucketName) {
        boolean exists = bucketService.bucketExists(bucketName);
        return ResponseEntity.ok(Map.of("exists", exists));
    }
}
