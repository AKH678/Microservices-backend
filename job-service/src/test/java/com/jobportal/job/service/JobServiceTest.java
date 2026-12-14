package com.jobportal.job.service;

import com.jobportal.job.dto.JobRequest;
import com.jobportal.job.dto.JobResponse;
import com.jobportal.job.exception.AccessDeniedOwnershipException;
import com.jobportal.job.kafka.JobEventProducer;
import com.jobportal.job.model.EmploymentType;
import com.jobportal.job.model.Job;
import com.jobportal.job.model.JobStatus;
import com.jobportal.job.repository.JobRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

    @Mock
    private JobRepository jobRepository;
    @Mock
    private JobEventProducer jobEventProducer;

    @InjectMocks
    private JobService jobService;

    private static Job job(Long employerId, JobStatus status) {
        return Job.builder()
                .id(1L).title("Backend Engineer").company("Acme")
                .employmentType(EmploymentType.FULL_TIME)
                .employerId(employerId).status(status)
                .skills(new ArrayList<>(List.of("Java")))
                .build();
    }

    @Test
    void nonOwnerCannotCloseJob() {
        when(jobRepository.findById(1L)).thenReturn(Optional.of(job(10L, JobStatus.OPEN)));

        assertThatThrownBy(() -> jobService.closeJob(1L, 99L, false))
                .isInstanceOf(AccessDeniedOwnershipException.class);
        verify(jobEventProducer, never()).publishJobClosed(any());
    }

    @Test
    void ownerClosesJobAndPublishesEvent() {
        when(jobRepository.findById(1L)).thenReturn(Optional.of(job(10L, JobStatus.OPEN)));
        when(jobRepository.save(any(Job.class))).thenAnswer(invocation -> invocation.getArgument(0));

        jobService.closeJob(1L, 10L, false);

        verify(jobEventProducer).publishJobClosed(argThat(j -> j.getStatus() == JobStatus.CLOSED));
    }

    @Test
    void closingAnAlreadyClosedJobDoesNothing() {
        when(jobRepository.findById(1L)).thenReturn(Optional.of(job(10L, JobStatus.CLOSED)));

        jobService.closeJob(1L, 10L, false);

        verify(jobRepository, never()).save(any());
        verifyNoInteractions(jobEventProducer);
    }

    @Test
    void adminCanDeleteAnyJob() {
        Job existing = job(10L, JobStatus.OPEN);
        when(jobRepository.findById(1L)).thenReturn(Optional.of(existing));

        jobService.deleteJob(1L, 99L, true);

        verify(jobRepository).delete(existing);
    }

    @Test
    void createJobWithoutSkillsStoresEmptyListAndPublishesEvent() {
        when(jobRepository.save(any(Job.class))).thenAnswer(invocation -> invocation.getArgument(0));
        JobRequest request = new JobRequest("Backend Engineer", null, "Acme", "Pune",
                EmploymentType.FULL_TIME, null, null, null);

        JobResponse response = jobService.createJob(request, 5L);

        assertThat(response.skills()).isEmpty();
        assertThat(response.employerId()).isEqualTo(5L);
        assertThat(response.status()).isEqualTo(JobStatus.OPEN);
        verify(jobEventProducer).publishJobPosted(any(Job.class));
    }

    @Test
    void salaryRangeMustBeOrdered() {
        JobRequest invalid = new JobRequest("T", null, "Acme", null, EmploymentType.CONTRACT, 100.0, 50.0, null);
        JobRequest valid = new JobRequest("T", null, "Acme", null, EmploymentType.CONTRACT, 50.0, 100.0, null);

        assertThat(invalid.isSalaryRangeValid()).isFalse();
        assertThat(valid.isSalaryRangeValid()).isTrue();
    }
}
