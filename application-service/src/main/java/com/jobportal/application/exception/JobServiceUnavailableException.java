package com.jobportal.application.exception;

/** Raised when job-service cannot be reached (retries exhausted or circuit breaker open). */
public class JobServiceUnavailableException extends RuntimeException {
    public JobServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
