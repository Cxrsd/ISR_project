package app.planner.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.net.URI;

@Configuration
public class S3Config {

    private static final Logger log = LoggerFactory.getLogger(S3Config.class);
    private final YandexCloudS3Properties properties;

    public S3Config(YandexCloudS3Properties properties) {
        this.properties = properties;
    }

    @Bean
    @ConditionalOnProperty(prefix = "yandex.cloud.s3", name = "enabled", havingValue = "true")
    public S3Client s3Client() {
        log.info("Initializing Yandex Object Storage client with endpoint={}, region={}, accessKey={}, bucket={}",
                properties.getEndpoint(),
                properties.getRegion(),
                properties.getAccessKey(),
                properties.getBucket()); // Helps verify env-derived configuration during startup diagnostics.
        var credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create(
                properties.getAccessKey(),
                properties.getSecretKey()
        ));
        return S3Client.builder()
                .region(Region.of(properties.getRegion()))
                .credentialsProvider(credentials)
                // Object Storage требует path-style обращения к бакету, когда используется свой endpoint.
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .endpointOverride(URI.create(properties.getEndpoint()))
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .build();
    }

    @Bean
    public ApplicationRunner missingYandexS3Warning() {
        return args -> {
            if (!properties.isEnabled() || properties.isConfigured()) {
                return;
            }
            log.warn("Yandex Object Storage интеграция отключена: задайте переменные YANDEX_CLOUD_S3_ENDPOINT, YANDEX_CLOUD_S3_REGION, YANDEX_CLOUD_S3_ACCESS_KEY, YANDEX_CLOUD_S3_SECRET_KEY и YANDEX_CLOUD_S3_BUCKET.");
        };
    }

}
