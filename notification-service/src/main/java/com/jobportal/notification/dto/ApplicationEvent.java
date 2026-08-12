package com.jobportal.notification.dto;

/** Local mirror of application-service's ApplicationEvent payload. */
public record ApplicationEvent(
        Long applicationId,
        Long jobId,
        String jobTitle,
        Long employerId,
        Long applicantId,
        String eventType,
        String status
) {}
