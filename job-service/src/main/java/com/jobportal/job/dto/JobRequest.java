package com.jobportal.job.dto;

import com.jobportal.job.model.EmploymentType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

public record JobRequest(
        @NotBlank @Size(max = 255) String title,
        @Size(max = 4000) String description,
        @NotBlank @Size(max = 255) String company,
        @Size(max = 255) String location,
        @NotNull EmploymentType employmentType,
        @PositiveOrZero Double minSalary,
        @PositiveOrZero Double maxSalary,
        @Size(max = 30) List<@NotBlank @Size(max = 100) String> skills
) {
    @AssertTrue(message = "minSalary must not be greater than maxSalary")
    public boolean isSalaryRangeValid() {
        return minSalary == null || maxSalary == null || minSalary <= maxSalary;
    }
}
