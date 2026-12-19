package com.crackers.vinayakatraders.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record TempBillIDRequest(
        @NotNull(message = "ID is required")
        @Positive(message = "ID must be positive")
        Long id
) {
}
