package com.jobportal.application.service;

import com.jobportal.application.client.JobServiceGateway;
import com.jobportal.application.dto.ApplicationResponse;
import com.jobportal.application.dto.ApplyRequest;
import com.jobportal.application.dto.JobDto;
import com.jobportal.application.exception.AccessDeniedOwnershipException;
import com.jobportal.application.exception.DuplicateApplicationException;
import com.jobportal.application.exception.InvalidJobStateException;
import com.jobportal.application.exception.ResourceNotFoundException;
import com.jobportal.application.kafka.ApplicationEventProducer;
import com.jobportal.application.model.ApplicationStatus;
import com.jobportal.application.model.JobApplication;
import com.jobportal.application.repository.JobApplicationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ApplicationService {

    private final JobApplicationRepository applicationRepository;
    private final JobServiceGateway jobServiceGateway;
    private final ApplicationEventProducer eventProducer;

    public ApplicationResponse apply(ApplyRequest request, Long applicantId, String applicantEmail) {
        if (applicationRepository.existsByJobIdAndApplicantId(request.jobId(), applicantId)) {
            throw new DuplicateApplicationException("You have already applied to this job");
        }

        // Synchronous inter-service REST call (Feign + Eureka), protected by a Resilience4j
        // circuit breaker and retry, to validate that the job exists and is open.
        JobDto job = jobServiceGateway.getJob(request.jobId());
        if (!"OPEN".equals(job.status())) {
            throw new InvalidJobStateException("This job is no longer accepting applications");
        }

        JobApplication application = JobApplication.builder()
                .jobId(job.id())
                .jobTitle(job.title())
                .employerId(job.employerId())
                .applicantId(applicantId)
                .applicantEmail(applicantEmail)
                .resumeUrl(request.resumeUrl())
                .coverLetter(request.coverLetter())
                .status(ApplicationStatus.APPLIED)
                .build();

        JobApplication saved = applicationRepository.save(application);
        eventProducer.publishSubmitted(saved);
        return ApplicationResponse.from(saved);
    }

    public List<ApplicationResponse> getMyApplications(Long applicantId) {
        return applicationRepository.findByApplicantId(applicantId).stream()
                .map(ApplicationResponse::from)
                .toList();
    }

    public List<ApplicationResponse> getApplicationsForJob(Long jobId, Long callerId, boolean isAdmin) {
        List<JobApplication> applications = applicationRepository.findByJobId(jobId);
        if (!isAdmin && !applications.isEmpty() && !applications.get(0).getEmployerId().equals(callerId)) {
            throw new AccessDeniedOwnershipException("You do not own the job these applications belong to");
        }
        return applications.stream().map(ApplicationResponse::from).toList();
    }

    public ApplicationResponse updateStatus(Long applicationId, ApplicationStatus newStatus, Long callerId, boolean isAdmin) {
        JobApplication application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with id: " + applicationId));

        if (!isAdmin && !application.getEmployerId().equals(callerId)) {
            throw new AccessDeniedOwnershipException("You do not own the job this application belongs to");
        }

        if (application.getStatus() == newStatus) {
            return ApplicationResponse.from(application); // no change, no duplicate notification
        }
        application.setStatus(newStatus);
        JobApplication saved = applicationRepository.save(application);
        eventProducer.publishStatusUpdated(saved);
        return ApplicationResponse.from(saved);
    }
}
