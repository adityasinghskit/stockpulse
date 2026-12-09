package com.stockpulse.advisor.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockpulse.advisor.InvalidRecommendationException;
import java.math.BigDecimal;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Tolerant reader for model output: accepts code fences and stray prose around the JSON
 * object, then strictly checks each field it is asked for.
 */
@Component
public class LlmJsonParser {

    private final ObjectMapper mapper;

    public LlmJsonParser(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public JsonNode parseObject(String raw) {
        if (raw == null || raw.isBlank()) throw invalid("empty LLM response");
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) throw invalid("no JSON object in LLM response: " + preview(raw));
        try {
            JsonNode node = mapper.readTree(raw.substring(start, end + 1));
            if (!node.isObject()) throw invalid("LLM response is not a JSON object");
            return node;
        } catch (JsonProcessingException e) {
            throw invalid("unparseable LLM JSON (" + e.getOriginalMessage() + "): " + preview(raw));
        }
    }

    public BigDecimal requireDecimal(JsonNode node, String field) {
        JsonNode v = require(node, field);
        if (v.isNumber()) return v.decimalValue();
        if (v.isTextual()) {
            try {
                return new BigDecimal(v.asText().replace("$", "").replace(",", "").trim());
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        throw invalid("'%s' is not a number: %s".formatted(field, v));
    }

    /** Must be a whole number; 150.0 is accepted, 150.5 is not. */
    public int requireInt(JsonNode node, String field) {
        BigDecimal value = requireDecimal(node, field);
        try {
            return value.stripTrailingZeros().intValueExact();
        } catch (ArithmeticException e) {
            throw invalid("'%s' must be a whole number, got %s".formatted(field, value.toPlainString()));
        }
    }

    public Integer optionalInt(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : requireInt(node, field);
    }

    public double requireDouble(JsonNode node, String field) {
        return requireDecimal(node, field).doubleValue();
    }

    public String requireText(JsonNode node, String field) {
        JsonNode v = require(node, field);
        if (!v.isTextual() || v.asText().isBlank()) throw invalid("'%s' must be non-empty text".formatted(field));
        return v.asText();
    }

    /** Lenient enum read: unknown values become null rather than failing, since callers can recompute them. */
    public <E extends Enum<E>> E optionalEnum(JsonNode node, String field, Class<E> type) {
        JsonNode v = node.get(field);
        if (v == null || !v.isTextual()) return null;
        try {
            return Enum.valueOf(type, v.asText().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static JsonNode require(JsonNode node, String field) {
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) throw invalid("missing field '" + field + "'");
        return v;
    }

    private static String preview(String raw) {
        String flat = raw.replaceAll("\\s+", " ").strip();
        return flat.length() <= 120 ? flat : flat.substring(0, 120) + "…";
    }

    private static InvalidRecommendationException invalid(String message) {
        return new InvalidRecommendationException(message);
    }
}
