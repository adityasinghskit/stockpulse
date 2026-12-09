package com.stockpulse.advisor;

/** A strategy returned output that is unparseable or breaks a guardrail. Triggers fallback. */
public class InvalidRecommendationException extends RuntimeException {
    public InvalidRecommendationException(String message) { super(message); }
}
