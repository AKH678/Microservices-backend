package com.jobportal.application.dto;

/** Minimal projection of job-service's JobResponse, fetched via Feign for validation. */
public record JobDto(
        Long id,
        String title,
        String company,
        Long employerId,
        String status
) {}
