package app.planner.service;

/**
 * Результат распознавания текста из Yandex Vision API.
 * Содержит как текст, так и данные о границах для визуализации.
 */
public class VisionOcrResult {
    private final String extractedText;
    private final String boundingBoxDataJson;

    public VisionOcrResult(String extractedText, String boundingBoxDataJson) {
        this.extractedText = extractedText;
        this.boundingBoxDataJson = boundingBoxDataJson;
    }

    public String getExtractedText() {
        return extractedText;
    }

    public String getBoundingBoxDataJson() {
        return boundingBoxDataJson;
    }
}
