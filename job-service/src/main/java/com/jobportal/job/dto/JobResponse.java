package com.jobportal.job.dto;

import com.jobportal.job.model.EmploymentType;
import com.jobportal.job.model.Job;
import com.jobportal.job.model.JobStatus;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public record JobResponse(
        Long id,
        String title,
        String description,
        String company,
        String location,
        EmploymentType employmentType,
        Double minSalary,
        Double maxSalary,
        List<String> skills,
        Long employerId,
        JobStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) implements Serializable {
    /**
     * Copies the lazily-loaded skills collection into a plain list. Must be called inside a
     * transaction: with open-in-view disabled, handing Hibernate's PersistentBag to Jackson after
     * the session closes throws LazyInitializationException.
     */
    public static JobResponse from(Job job) {
        List<String> skills = job.getSkills() == null ? List.of() : new ArrayList<>(job.getSkills());
        return new JobResponse(
                job.getId(), job.getTitle(), job.getDescription(), job.getCompany(),
                job.getLocation(), job.getEmploymentType(), job.getMinSalary(), job.getMaxSalary(),
                skills, job.getEmployerId(), job.getStatus(), job.getCreatedAt(), job.getUpdatedAt());
    }
}
