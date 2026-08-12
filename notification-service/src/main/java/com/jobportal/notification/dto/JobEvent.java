package com.jobportal.notification.dto;

/**
 * Local mirror of job-service's JobEvent payload. Field names must match
 * exactly for Jackson's record deserialization to populate them; see
 * KafkaConsumerConfig for how the "jobEvent" type-id header maps to this class.
 */
public record JobEvent(
        Long jobId,
        String title,
        String company,
        Long employerId,
        String eventType
) {}
