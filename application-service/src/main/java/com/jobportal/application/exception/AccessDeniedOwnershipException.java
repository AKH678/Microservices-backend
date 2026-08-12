package com.jobportal.application.exception;

public class AccessDeniedOwnershipException extends RuntimeException {
    public AccessDeniedOwnershipException(String message) {
        super(message);
    }
}
