package com.crackers.vinayakatraders.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record TempBillDetails(
        @NotBlank(message = "User is a required field")
        String user,

        @NotBlank(message = "Mobile is a required field")
        String mobile,

        @NotNull(message = "Grand total is required")
        @Positive(message = "Grand total must be greater than zero")
        Double grandTotal,

        Double finalizedAmt,

        @NotBlank(message = "Comments is a required field")
        @Size(min = 5, message = "Comments must be at least 5 characters")
        String comments,

        String discount,

        @NotEmpty(message = "Temp bill items cannot be empty")
        @Valid
        List<TempBillItemDto> tempBillItems
) {
}
