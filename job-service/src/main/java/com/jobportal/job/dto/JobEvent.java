package com.jobportal.job.dto;

import java.io.Serializable;

/** Published to the "job-events" Kafka topic whenever a job is posted or closed. */
public record JobEvent(
        Long jobId,
        String title,
        String company,
        Long employerId,
        String eventType
) implements Serializable {}
