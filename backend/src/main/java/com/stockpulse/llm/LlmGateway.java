package com.stockpulse.llm;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Transport only: send a system + user prompt to an OpenAI-compatible chat-completions
 * endpoint (here a LiteLLM gateway) and return the raw text. Parsing, validation and
 * fallback belong to the callers. Every failure surfaces as {@link LlmException}.
 */
@Component
public class LlmGateway {

    private static final Logger log = LoggerFactory.getLogger(LlmGateway.class);

    private final LlmProperties props;
    private final RestClient http;
    private volatile boolean jsonModeSupported;

    public LlmGateway(LlmProperties props, RestClient.Builder builder) {
        this.props = props;
        this.jsonModeSupported = props.jsonMode();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(props.connectTimeout()).build());
        factory.setReadTimeout(props.readTimeout());
        this.http = builder.requestFactory(factory).build();
    }

    @EventListener(ApplicationReadyEvent.class)
    void reportConfiguration() {
        if (props.isConfigured()) {
            log.info("LLM gateway configured: model={} url={}", props.model(), props.completionsUrl());
        } else {
            log.warn("LLM gateway not configured (set LLM_BASE_URL and LLM_API_KEY). "
                    + "AI strategies will fall back to rule-based recommendations.");
        }
    }

    public boolean isConfigured() {
        return props.isConfigured();
    }

    public String complete(String systemPrompt, String userPrompt) {
        if (!props.isConfigured()) {
            throw new LlmException("LLM not configured (LLM_BASE_URL / LLM_API_KEY unset)");
        }
        boolean useJsonMode = jsonModeSupported;
        try {
            return send(systemPrompt, userPrompt, useJsonMode);
        } catch (HttpClientErrorException.BadRequest e) {
            if (!useJsonMode) throw translate(e);
            // Some gateway/model pairs reject response_format; retry once without it and remember.
            log.warn("Gateway rejected response_format=json_object ({}); retrying without JSON mode", e.getStatusText());
            jsonModeSupported = false;
            try {
                return send(systemPrompt, userPrompt, false);
            } catch (RestClientException retry) {
                throw translate(retry);
            }
        } catch (RestClientException e) {
            throw translate(e);
        }
    }

    private String send(String systemPrompt, String userPrompt, boolean jsonMode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", props.model());
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)));
        if (jsonMode) {
            body.put("response_format", Map.of("type", "json_object"));
        }
        long started = System.nanoTime();
        RestClient.RequestBodySpec request = http.post()
                .uri(props.completionsUrl())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON);
        if (props.productHeader() != null && !props.productHeader().isBlank()) {
            request = request.header("product", props.productHeader());
        }
        JsonNode response = request.body(body).retrieve().body(JsonNode.class);
        log.debug("LLM call took {} ms", (System.nanoTime() - started) / 1_000_000);

        String content = response == null ? null
                : response.path("choices").path(0).path("message").path("content").asText(null);
        if (content == null || content.isBlank()) {
            String finish = response == null ? "no body" : response.path("choices").path(0).path("finish_reason").asText("unknown");
            throw new LlmException("LLM returned an empty completion (finish_reason=" + finish + ")");
        }
        return content;
    }

    private static LlmException translate(RestClientException e) {
        if (e instanceof RestClientResponseException r) {
            int status = r.getStatusCode().value();
            String kind = status == 429 ? "rate limit / quota exceeded" : status == 401 || status == 403 ? "auth rejected" : "HTTP error";
            return new LlmException("LLM %s (HTTP %d)".formatted(kind, status), e);
        }
        if (e instanceof ResourceAccessException) {
            return new LlmException("LLM unreachable or timed out: " + describe(e.getMostSpecificCause()), e);
        }
        return new LlmException("LLM call failed: " + describe(e), e);
    }

    /** Some I/O exceptions carry no message; fall back to the exception type so the reason is never "null". */
    private static String describe(Throwable t) {
        String message = t.getMessage();
        String type = t.getClass().getSimpleName();
        return message == null || message.isBlank() ? type : type + ": " + message;
    }
}
