package com.jobportal.application.dto;

import com.jobportal.application.model.ApplicationStatus;
import com.jobportal.application.model.JobApplication;

import java.time.LocalDateTime;

public record ApplicationResponse(
        Long id,
        Long jobId,
        String jobTitle,
        Long employerId,
        Long applicantId,
        String applicantEmail,
        String resumeUrl,
        String coverLetter,
        ApplicationStatus status,
        LocalDateTime appliedAt,
        LocalDateTime updatedAt
) {
    public static ApplicationResponse from(JobApplication app) {
        return new ApplicationResponse(
                app.getId(), app.getJobId(), app.getJobTitle(), app.getEmployerId(), app.getApplicantId(),
                app.getApplicantEmail(), app.getResumeUrl(), app.getCoverLetter(), app.getStatus(), app.getAppliedAt(), app.getUpdatedAt());
    }
}
