package com.crackers.vinayakatraders.dto;

import java.math.BigDecimal;
import java.util.List;

public record TempBillResponse(
        Long id,
        String user,
        String mobile,
        String comments,
        BigDecimal grandTotal,
        Integer finalizedAmt,
        List<TempBillItemDto> items
) {
}
