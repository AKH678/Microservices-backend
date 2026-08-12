package com.jobportal.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ApplyRequest(
        @NotNull Long jobId,
        @NotBlank String resumeUrl,
        String coverLetter
) {}
