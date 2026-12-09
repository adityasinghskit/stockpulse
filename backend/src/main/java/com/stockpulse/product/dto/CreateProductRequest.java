package com.stockpulse.product.dto;

import com.stockpulse.common.Category;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateProductRequest(
        @NotBlank @Size(max = 64) String sku,
        @NotBlank @Size(max = 200) String name,
        @NotNull Category category,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal currentPrice,
        @Min(0) int stockLevel,
        @Min(0) int reorderThreshold,
        // Sprint 2 seams, optional today
        @Positive @Digits(integer = 8, fraction = 2) BigDecimal costPrice,
        @DecimalMin("0.0") @DecimalMax("0.9999") BigDecimal marginFloor,
        @Size(max = 64) String supplierId) {
}
