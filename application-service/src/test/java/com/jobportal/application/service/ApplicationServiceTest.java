package com.jobportal.application.service;

import com.jobportal.application.client.JobServiceGateway;
import com.jobportal.application.dto.ApplicationResponse;
import com.jobportal.application.dto.ApplyRequest;
import com.jobportal.application.dto.JobDto;
import com.jobportal.application.exception.AccessDeniedOwnershipException;
import com.jobportal.application.exception.DuplicateApplicationException;
import com.jobportal.application.exception.InvalidJobStateException;
import com.jobportal.application.kafka.ApplicationEventProducer;
import com.jobportal.application.model.ApplicationStatus;
import com.jobportal.application.model.JobApplication;
import com.jobportal.application.repository.JobApplicationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private JobApplicationRepository applicationRepository;
    @Mock
    private JobServiceGateway jobServiceGateway;
    @Mock
    private ApplicationEventProducer eventProducer;

    @InjectMocks
    private ApplicationService applicationService;

    private static final ApplyRequest REQUEST = new ApplyRequest(1L, "https://example.com/cv.pdf", "Hello");

    @Test
    void rejectsDuplicateApplicationWithoutCallingJobService() {
        when(applicationRepository.existsByJobIdAndApplicantId(1L, 2L)).thenReturn(true);

        assertThatThrownBy(() -> applicationService.apply(REQUEST, 2L, "seeker@example.com"))
                .isInstanceOf(DuplicateApplicationException.class);
        verifyNoInteractions(jobServiceGateway);
    }

    @Test
    void rejectsApplicationToClosedJob() {
        when(applicationRepository.existsByJobIdAndApplicantId(1L, 2L)).thenReturn(false);
        when(jobServiceGateway.getJob(1L)).thenReturn(new JobDto(1L, "Backend Engineer", "Acme", 9L, "CLOSED"));

        assertThatThrownBy(() -> applicationService.apply(REQUEST, 2L, "seeker@example.com"))
                .isInstanceOf(InvalidJobStateException.class);
        verify(applicationRepository, never()).save(any());
        verifyNoInteractions(eventProducer);
    }

    @Test
    void appliesToOpenJobAndPublishesEvent() {
        when(applicationRepository.existsByJobIdAndApplicantId(1L, 2L)).thenReturn(false);
        when(jobServiceGateway.getJob(1L)).thenReturn(new JobDto(1L, "Backend Engineer", "Acme", 9L, "OPEN"));
        when(applicationRepository.save(any(JobApplication.class))).thenAnswer(invocation -> {
            JobApplication app = invocation.getArgument(0);
            app.setId(100L);
            return app;
        });

        ApplicationResponse response = applicationService.apply(REQUEST, 2L, "seeker@example.com");

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.employerId()).isEqualTo(9L);
        assertThat(response.applicantEmail()).isEqualTo("seeker@example.com");
        assertThat(response.jobTitle()).isEqualTo("Backend Engineer");
        assertThat(response.status()).isEqualTo(ApplicationStatus.APPLIED);
        verify(eventProducer).publishSubmitted(any(JobApplication.class));
    }

    @Test
    void employerCannotUpdateApplicationForSomeoneElsesJob() {
        JobApplication application = JobApplication.builder()
                .id(100L).jobId(1L).employerId(9L).applicantId(2L)
                .status(ApplicationStatus.APPLIED).build();
        when(applicationRepository.findById(100L)).thenReturn(Optional.of(application));

        assertThatThrownBy(() -> applicationService.updateStatus(100L, ApplicationStatus.ACCEPTED, 55L, false))
                .isInstanceOf(AccessDeniedOwnershipException.class);
        verifyNoInteractions(eventProducer);
    }
}
