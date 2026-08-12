package com.jobportal.job.service;

import com.jobportal.job.dto.JobRequest;
import com.jobportal.job.dto.JobResponse;
import com.jobportal.job.exception.AccessDeniedOwnershipException;
import com.jobportal.job.exception.ResourceNotFoundException;
import com.jobportal.job.kafka.JobEventProducer;
import com.jobportal.job.model.Job;
import com.jobportal.job.model.JobStatus;
import com.jobportal.job.repository.JobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class JobService {

    private final JobRepository jobRepository;
    private final JobEventProducer jobEventProducer;

    @Cacheable(value = "jobsList", key = "'openJobs'")
    public List<JobResponse> getOpenJobs() {
        return jobRepository.findByStatus(JobStatus.OPEN).stream()
                .map(JobResponse::from)
                .toList();
    }

    @Cacheable(value = "job", key = "#id")
    public JobResponse getJobById(Long id) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found with id: " + id));
        return JobResponse.from(job);
    }

    public List<JobResponse> getJobsByEmployer(Long employerId) {
        return jobRepository.findByEmployerId(employerId).stream()
                .map(JobResponse::from)
                .toList();
    }

    @CacheEvict(value = "jobsList", key = "'openJobs'")
    public JobResponse createJob(JobRequest request, Long employerId) {
        Job job = Job.builder()
                .title(request.title())
                .description(request.description())
                .company(request.company())
                .location(request.location())
                .employmentType(request.employmentType())
                .minSalary(request.minSalary())
                .maxSalary(request.maxSalary())
                .skills(request.skills())
                .employerId(employerId)
                .status(JobStatus.OPEN)
                .build();

        Job saved = jobRepository.save(job);
        jobEventProducer.publishJobPosted(saved);
        return JobResponse.from(saved);
    }

    @Caching(evict = {
            @CacheEvict(value = "job", key = "#id"),
            @CacheEvict(value = "jobsList", key = "'openJobs'")
    })
    public JobResponse updateJob(Long id, JobRequest request, Long callerId, boolean isAdmin) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found with id: " + id));
        assertOwnerOrAdmin(job, callerId, isAdmin);

        job.setTitle(request.title());
        job.setDescription(request.description());
        job.setCompany(request.company());
        job.setLocation(request.location());
        job.setEmploymentType(request.employmentType());
        job.setMinSalary(request.minSalary());
        job.setMaxSalary(request.maxSalary());
        job.setSkills(request.skills());

        return JobResponse.from(jobRepository.save(job));
    }

    @Caching(evict = {
            @CacheEvict(value = "job", key = "#id"),
            @CacheEvict(value = "jobsList", key = "'openJobs'")
    })
    public void closeJob(Long id, Long callerId, boolean isAdmin) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found with id: " + id));
        assertOwnerOrAdmin(job, callerId, isAdmin);

        job.setStatus(JobStatus.CLOSED);
        Job saved = jobRepository.save(job);
        jobEventProducer.publishJobClosed(saved);
    }

    @Caching(evict = {
            @CacheEvict(value = "job", key = "#id"),
            @CacheEvict(value = "jobsList", key = "'openJobs'")
    })
    public void deleteJob(Long id, Long callerId, boolean isAdmin) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found with id: " + id));
        assertOwnerOrAdmin(job, callerId, isAdmin);
        jobRepository.delete(job);
    }

    private void assertOwnerOrAdmin(Job job, Long callerId, boolean isAdmin) {
        if (!isAdmin && !job.getEmployerId().equals(callerId)) {
            throw new AccessDeniedOwnershipException("You do not own this job posting");
        }
    }
}
