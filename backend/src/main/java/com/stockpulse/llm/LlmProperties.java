package com.stockpulse.llm;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * OpenAI-compatible chat-completions gateway settings. The API key comes from the
 * LLM_API_KEY environment variable and is never committed.
 */
@ConfigurationProperties("llm")
public record LlmProperties(String baseUrl,
                            String apiKey,
                            String model,
                            String productHeader,
                            Duration connectTimeout,
                            Duration readTimeout,
                            boolean jsonMode) {

    public boolean isConfigured() {
        return baseUrl != null && !baseUrl.isBlank() && apiKey != null && !apiKey.isBlank();
    }

    public String completionsUrl() {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base.endsWith("/v1") ? base + "/chat/completions" : base + "/v1/chat/completions";
    }
}
