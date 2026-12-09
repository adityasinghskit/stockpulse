package com.stockpulse.config.dto;

import jakarta.validation.constraints.Size;

/** Either field may be omitted to leave that strategy unchanged. */
public record StrategyUpdateRequest(@Size(min = 1, max = 40) String pricing, @Size(min = 1, max = 40) String reorder) {
}
