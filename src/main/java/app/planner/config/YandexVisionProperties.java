package app.planner.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Настройки для Yandex Vision API (OCR распознавание текста).
 */
@Component
@ConfigurationProperties(prefix = "yandex.vision")
public class YandexVisionProperties {

    private boolean enabled;
    private String endpoint;
    private String apiKey;
    private String iamToken;
    private String folderId;

    public YandexVisionProperties() {
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getIamToken() {
        return iamToken;
    }

    public void setIamToken(String iamToken) {
        this.iamToken = iamToken;
    }

    public String getFolderId() {
        return folderId;
    }

    public void setFolderId(String folderId) {
        this.folderId = folderId;
    }

    /**
     * Проверяет, что все необходимые параметры для Vision API настроены.
     * Поддерживает два метода аутентификации:
     * 1. IAM Token (предпочтительно) - требует iamToken и folderId
     * 2. API Key (устаревший) - требует только apiKey
     */
    public boolean isConfigured() {
        if (!enabled || !StringUtils.hasText(endpoint)) {
            return false;
        }

        // Проверяем IAM Token аутентификацию (приоритет)
        if (StringUtils.hasText(iamToken) && StringUtils.hasText(folderId)) {
            return true;
        }

        // Fallback на API Key
        return StringUtils.hasText(apiKey);
    }

    /**
     * Определяет, используется ли IAM Token аутентификация.
     */
    public boolean usesIamToken() {
        return StringUtils.hasText(iamToken);
    }
}
