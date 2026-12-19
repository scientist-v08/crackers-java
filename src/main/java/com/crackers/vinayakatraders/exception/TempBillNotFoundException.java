package com.crackers.vinayakatraders.exception;

public class TempBillNotFoundException extends RuntimeException {
    public TempBillNotFoundException() {
        super("temporary bill not found");
    }
}
