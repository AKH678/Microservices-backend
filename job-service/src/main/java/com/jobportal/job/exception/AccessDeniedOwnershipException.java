package com.jobportal.job.exception;

public class AccessDeniedOwnershipException extends RuntimeException {
    public AccessDeniedOwnershipException(String message) {
        super(message);
    }
}
