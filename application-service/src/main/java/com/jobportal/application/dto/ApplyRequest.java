package com.jobportal.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ApplyRequest(
        @NotNull Long jobId,
        // Only http(s) links: the URL is shown to employers as a clickable link.
        @NotBlank @Size(max = 1000)
        @Pattern(regexp = "^https?://\\S+$", message = "must be an http or https link") String resumeUrl,
        @Size(max = 2000) String coverLetter
) {}
