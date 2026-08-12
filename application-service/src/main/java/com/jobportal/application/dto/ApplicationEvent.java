package com.jobportal.application.dto;

import java.io.Serializable;

/** Published to the "application-events" Kafka topic on submission or status change. */
public record ApplicationEvent(
        Long applicationId,
        Long jobId,
        String jobTitle,
        Long employerId,
        Long applicantId,
        String eventType,
        String status
) implements Serializable {}
