package com.stockpulse.product.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Simulated sale. Quantity defaults to 1 when omitted. */
public record OrderRequest(@Min(1) @Max(10_000) Integer quantity) {

    public int quantityOrDefault() {
        return quantity == null ? 1 : quantity;
    }
}
