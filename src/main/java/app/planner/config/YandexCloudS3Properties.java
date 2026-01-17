package app.planner.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Настройки подключения к Yandex Object Storage через совместимый S3 SDK.
 */
@Component
@ConfigurationProperties(prefix = "yandex.cloud.s3")
public class YandexCloudS3Properties {

    private boolean enabled;
    private String endpoint;
    private String region;
    private String accessKey;
    private String secretKey;
    private String bucket; // обратная совместимость #TODO рефактор
    private List<BucketConfig> buckets = new ArrayList<>();

    public YandexCloudS3Properties() {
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

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public String getAccessKey() {
        return accessKey;
    }

    public void setAccessKey(String accessKey) {
        this.accessKey = accessKey;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public String getBucket() {
        return bucket;
    }

    public void setBucket(String bucket) {
        this.bucket = bucket;
    }

    public List<BucketConfig> getBuckets() {
        return buckets;
    }

    public void setBuckets(List<BucketConfig> buckets) {
        this.buckets = buckets;
    }

    /**
     * Используется для предупреждения о пропущенной конфигурации только тогда,
     * когда интеграция реально включена, иначе лишний шум в логах.
     */
    public boolean isConfigured() {
        return enabled
                && StringUtils.hasText(endpoint)
                && StringUtils.hasText(region)
                && StringUtils.hasText(accessKey)
                && StringUtils.hasText(secretKey)
                && StringUtils.hasText(bucket);
    }

    /**
     * Конфигурация отдельного бакета.
     */
    public static class BucketConfig {
        private String name;
        private String endpoint;
        private String region;
        private String accessKey;
        private String secretKey;

        public BucketConfig() {
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getEndpoint() {
            return endpoint;
        }

        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }

        public String getRegion() {
            return region;
        }

        public void setRegion(String region) {
            this.region = region;
        }

        public String getAccessKey() {
            return accessKey;
        }

        public void setAccessKey(String accessKey) {
            this.accessKey = accessKey;
        }

        public String getSecretKey() {
            return secretKey;
        }

        public void setSecretKey(String secretKey) {
            this.secretKey = secretKey;
        }

        public boolean isConfigured() {
            return StringUtils.hasText(name)
                    && StringUtils.hasText(endpoint)
                    && StringUtils.hasText(region)
                    && StringUtils.hasText(accessKey)
                    && StringUtils.hasText(secretKey);
        }
    }
}
