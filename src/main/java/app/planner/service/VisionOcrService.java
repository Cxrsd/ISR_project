package app.planner.service;

import app.planner.config.YandexCloudS3Properties;
import app.planner.config.YandexVisionProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.util.Base64;
import java.util.Map;

/**
 * Сервис для распознавания текста на изображениях через Yandex Vision API.
 */
@Service
@ConditionalOnProperty(name = {"yandex.vision.enabled", "yandex.cloud.s3.enabled"}, havingValue = "true")
public class VisionOcrService {

    private static final Logger log = LoggerFactory.getLogger(VisionOcrService.class);

    private final YandexVisionProperties visionProperties;
    private final YandexCloudS3Properties s3Properties;
    private final S3Client s3Client;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public VisionOcrService(
            YandexVisionProperties visionProperties,
            YandexCloudS3Properties s3Properties,
            S3Client s3Client,
            ObjectMapper objectMapper
    ) {
        this.visionProperties = visionProperties;
        this.s3Properties = s3Properties;
        this.s3Client = s3Client;
        this.objectMapper = objectMapper;

        String authMethod = visionProperties.usesIamToken() ? "IAM Token" : "API Key";
        log.info("Initializing Yandex Vision API client with endpoint={}, authMethod={}, isConfigured={}",
                visionProperties.getEndpoint(),
                authMethod,
                visionProperties.isConfigured());

        String authHeader;
        if (visionProperties.usesIamToken()) {
            authHeader = "Bearer " + visionProperties.getIamToken();
        } else {
            authHeader = "Api-Key " + visionProperties.getApiKey();
        }

        this.restClient = RestClient.builder()
                .baseUrl(visionProperties.getEndpoint())
                .defaultHeader("Authorization", authHeader)
                .build();
    }

    /**
     * Извлекает текст из изображения, хранящегося в S3.
     *
     * @param bucketName имя бакета
     * @param fileKey ключ файла в S3
     * @return результат OCR с текстом и данными о границах
     */
    public VisionOcrResult extractText(String bucketName, String fileKey) {
        if (!visionProperties.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Yandex Vision API не настроен. Укажите YANDEX_VISION_IAM_TOKEN и YANDEX_VISION_FOLDER_ID, либо YANDEX_VISION_API_KEY");
        }

        log.info("Starting OCR extraction for file: {} in bucket: {}", fileKey, bucketName);

        // 1. Загружаем изображение из S3
        byte[] imageBytes = downloadImageFromS3(bucketName, fileKey);

        // 2. Конвертируем в Base64
        String base64Image = Base64.getEncoder().encodeToString(imageBytes);

        // 3. Формируем запрос к Vision API
        Map<String, Object> request = buildVisionApiRequest(base64Image);

        try {
            // 4. Отправляем запрос
            String responseBody = restClient.post()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(String.class);

            // 5. Парсим ответ
            String extractedText = parseVisionApiResponse(responseBody);

            // 6. Извлекаем данные о границах для визуализации
            String boundingBoxData = extractBoundingBoxData(responseBody);

            log.info("OCR extraction completed successfully for file: {}", fileKey);
            return new VisionOcrResult(extractedText, boundingBoxData);

        } catch (Exception e) {
            log.error("Failed to extract text from image: {} in bucket: {}", fileKey, bucketName, e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Не удалось распознать текст: " + e.getMessage(), e);
        }
    }

    /**
     * Загружает изображение из S3.
     */
    private byte[] downloadImageFromS3(String bucketName, String fileKey) {
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(fileKey)
                    .build();

            ResponseInputStream<GetObjectResponse> response = s3Client.getObject(request);
            return response.readAllBytes();

        } catch (S3Exception e) {
            log.error("Failed to download image from S3: {} / {}", bucketName, fileKey, e);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Файл не найден в хранилище", e);
        } catch (IOException e) {
            log.error("Failed to read image bytes", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Ошибка чтения файла", e);
        }
    }

    /**
     * Формирует запрос к Yandex Vision API.
     *
     * Формат запроса:
     * - При использовании IAM Token: folderId обязателен
     * - При использовании API Key: folderId НЕ указывается (автоматически определяется)
     */
    private Map<String, Object> buildVisionApiRequest(String base64Image) {
        Map<String, Object> analyzeSpec = Map.of(
            "content", base64Image,
            "features", java.util.List.of(
                Map.of(
                    "type", "TEXT_DETECTION",
                    "text_detection_config", Map.of(
                        "language_codes", java.util.List.of("ru", "en")
                    )
                )
            )
        );

        // При использовании IAM Token требуется folderId
        if (visionProperties.usesIamToken()) {
            return Map.of(
                "folderId", visionProperties.getFolderId(),
                "analyze_specs", java.util.List.of(analyzeSpec)
            );
        } else {
            // При использовании API Key folderId НЕ указывается
            return Map.of(
                "analyze_specs", java.util.List.of(analyzeSpec)
            );
        }
    }

    /**
     * Парсит ответ от Yandex Vision API и извлекает текст.
     *
     * Формат ответа:
     * {
     *   "results": [{
     *     "results": [{
     *       "textDetection": {
     *         "pages": [{
     *           "blocks": [{
     *             "lines": [{
     *               "words": [{
     *                 "text": "word",
     *                 "boundingBox": {...}
     *               }]
     *             }]
     *           }]
     *         }]
     *       }
     *     }]
     *   }]
     * }
     */
    private String parseVisionApiResponse(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            StringBuilder fullText = new StringBuilder();

            JsonNode results = root.path("results");
            if (results.isEmpty() || results.isNull()) {
                return "";
            }

            for (JsonNode result : results) {
                JsonNode textDetection = result.path("results").get(0).path("textDetection");
                JsonNode pages = textDetection.path("pages");

                for (JsonNode page : pages) {
                    JsonNode blocks = page.path("blocks");
                    for (JsonNode block : blocks) {
                        JsonNode lines = block.path("lines");
                        for (JsonNode line : lines) {
                            StringBuilder lineText = new StringBuilder();
                            JsonNode words = line.path("words");
                            for (JsonNode word : words) {
                                String text = word.path("text").asText();
                                if (!text.isEmpty()) {
                                    if (lineText.length() > 0) {
                                        lineText.append(" ");
                                    }
                                    lineText.append(text);
                                }
                            }
                            if (lineText.length() > 0) {
                                fullText.append(lineText).append("\n");
                            }
                        }
                    }
                }
            }

            return fullText.toString().trim();

        } catch (Exception e) {
            log.error("Failed to parse Vision API response", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Ошибка парсинга ответа Vision API", e);
        }
    }

    /**
     * Извлекает данные о границах (bounding boxes) из ответа Vision API.
     * Возвращает JSON с координатами обнаруженных слов и метаданными для визуализации.
     */
    private String extractBoundingBoxData(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            java.util.List<java.util.Map<String, Object>> words = new java.util.ArrayList<>();

            JsonNode results = root.path("results");
            if (results.isEmpty() || results.isNull()) {
                return "[]";
            }

            for (JsonNode result : results) {
                JsonNode textDetection = result.path("results").get(0).path("textDetection");
                JsonNode pages = textDetection.path("pages");

                JsonNode languages = textDetection.path("languages");
                java.util.List<String> detectedLanguages = new java.util.ArrayList<>();
                if (languages.isArray()) {
                    for (JsonNode lang : languages) {
                        String langCode = lang.path("languageCode").asText();
                        if (!langCode.isEmpty()) {
                            detectedLanguages.add(langCode);
                        }
                    }
                }

                for (JsonNode page : pages) {
                    int pageWidth = page.path("width").asInt();
                    int pageHeight = page.path("height").asInt();

                    JsonNode blocks = page.path("blocks");
                    for (JsonNode block : blocks) {
                        JsonNode lines = block.path("lines");
                        for (JsonNode line : lines) {
                            JsonNode wordsNode = line.path("words");
                            for (JsonNode word : wordsNode) {
                                String text = word.path("text").asText();
                                JsonNode boundingBox = word.path("boundingBox");
                                JsonNode vertices = boundingBox.path("vertices");

                                if (vertices.size() >= 4) {
                                    java.util.Map<String, Object> wordData = new java.util.HashMap<>();
                                    wordData.put("text", text);

                                    java.util.List<java.util.Map<String, Integer>> coords = new java.util.ArrayList<>();
                                    for (JsonNode vertex : vertices) {
                                        java.util.Map<String, Integer> point = new java.util.HashMap<>();
                                        point.put("x", vertex.path("x").asInt());
                                        point.put("y", vertex.path("y").asInt());
                                        coords.add(point);
                                    }
                                    wordData.put("vertices", coords);

                                    // Add metadata
                                    wordData.put("languages", detectedLanguages);
                                    wordData.put("pageWidth", pageWidth);
                                    wordData.put("pageHeight", pageHeight);
                                    wordData.put("length", text.length());

                                    words.add(wordData);
                                }
                            }
                        }
                    }
                }
            }

            return objectMapper.writeValueAsString(words);

        } catch (Exception e) {
            log.error("Failed to extract bounding box data", e);
            return "[]";
        }
    }
}
