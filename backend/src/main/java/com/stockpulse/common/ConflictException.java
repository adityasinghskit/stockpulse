package com.stockpulse.common;

/** A request that is well-formed but conflicts with current state (HTTP 409). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) { super(message); }
}
