package com.stockpulse.llm;

/** The LLM could not be reached or returned an error. Callers fall back to rule strategies. */
public class LlmException extends RuntimeException {
    public LlmException(String message) { super(message); }
    public LlmException(String message, Throwable cause) { super(message, cause); }
}
