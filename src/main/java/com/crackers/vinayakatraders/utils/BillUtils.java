package com.crackers.vinayakatraders.utils;

import org.springframework.stereotype.Component;

@Component
public class BillUtils {
    public double parseDiscount(String discount) {

        String value = discount.trim();

        if (value.endsWith("%")) {
            value = value.substring(0, value.length() - 1).trim();
        }

        double parsed;

        try {
            parsed = Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid discount: " + discount, ex);
        }

        if (!Double.isFinite(parsed)) {
            throw new IllegalArgumentException("Invalid discount: " + discount);
        }

        return parsed >= 1
                ? 1 - (parsed / 100.0)
                : parsed;
    }

    public double calculateSubTotal(
            String item,
            double mrpOrNet,
            double quantity,
            double discountMultiplier
    ) {

        double subtotal = item.startsWith("Other")
                ? mrpOrNet * quantity
                : mrpOrNet * quantity * discountMultiplier;

        return Math.round(subtotal * 100.0) / 100.0;
    }
}
