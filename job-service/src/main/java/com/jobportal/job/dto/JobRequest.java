package com.jobportal.job.dto;

import com.jobportal.job.model.EmploymentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record JobRequest(
        @NotBlank String title,
        String description,
        @NotBlank String company,
        String location,
        @NotNull EmploymentType employmentType,
        Double minSalary,
        Double maxSalary,
        List<String> skills
) {}
