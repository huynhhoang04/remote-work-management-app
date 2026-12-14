package com.example.remoteapp.ai;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Bean HTTP cho OpenRouter (không dùng SDK Java — OpenRouter chỉ có SDK TS/Python/Go).
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    /**
     * RestClient trỏ vào OpenRouter; header Authorization/attribution gắn mặc định.
     *
     * @param properties cấu hình AI
     * @return client dùng cho chat completions
     */
    @Bean
    public RestClient openRouterRestClient(AiProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(Math.max(5, properties.getTimeoutSeconds()) * 1000);
        return RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + properties.getApiKey())
                .defaultHeader("HTTP-Referer", properties.getReferer())
                .defaultHeader("X-OpenRouter-Title", properties.getTitle())
                .build();
    }
}
