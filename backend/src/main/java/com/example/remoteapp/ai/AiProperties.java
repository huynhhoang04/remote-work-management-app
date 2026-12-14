package com.example.remoteapp.ai;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình trợ lý AI (OpenRouter).
 *
 * @reference docs/plan-cai-to/06-ai-tro-ly.md
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    private boolean enabled = true;
    private String apiKey = "";
    private String model = "";
    private String baseUrl = "https://openrouter.ai/api/v1";
    private String referer = "https://remoteapp-backend.onrender.com";
    private String title = "RemoteApp";
    private int timeoutSeconds = 45;
    private int maxTokens = 1500;
    private double temperature = 0.2;
    private int historyDays = 7;
    private int historyLimit = 120;
    private int documentLimit = 50;
    private int documentChars = 8000;
    private int maxToolRounds = 4;
    private long workerIntervalMs = 5000;
    private long workerInitialDelayMs = 15000;
    private int maxAttempts = 2;

    /** Chỉ gọi OpenRouter khi có đủ key + model và không bị tắt. */
    public boolean isConfigured() {
        return enabled && apiKey != null && !apiKey.isBlank()
                && model != null && !model.isBlank();
    }
}
