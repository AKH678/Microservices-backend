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
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static com.jobportal.job.config.RedisConfig.JOB_CACHE;
import static com.jobportal.job.config.RedisConfig.OPEN_JOBS_CACHE;

@Service
@RequiredArgsConstructor
public class JobService {

    private final JobRepository jobRepository;
    private final JobEventProducer jobEventProducer;

    @Cacheable(value = OPEN_JOBS_CACHE, key = "'openJobs'")
    @Transactional(readOnly = true)
    public List<JobResponse> getOpenJobs() {
        return jobRepository.findByStatusOrderByCreatedAtDesc(JobStatus.OPEN).stream()
                .map(JobResponse::from)
                .toList();
    }

    @Cacheable(value = JOB_CACHE, key = "#id")
    @Transactional(readOnly = true)
    public JobResponse getJobById(Long id) {
        return JobResponse.from(findJob(id));
    }

    @Transactional(readOnly = true)
    public List<JobResponse> getJobsByEmployer(Long employerId) {
        return jobRepository.findByEmployerIdOrderByCreatedAtDesc(employerId).stream()
                .map(JobResponse::from)
                .toList();
    }

    @CacheEvict(value = OPEN_JOBS_CACHE, key = "'openJobs'")
    @Transactional
    public JobResponse createJob(JobRequest request, Long employerId) {
        Job job = Job.builder()
                .title(request.title())
                .description(request.description())
                .company(request.company())
                .location(request.location())
                .employmentType(request.employmentType())
                .minSalary(request.minSalary())
                .maxSalary(request.maxSalary())
                .skills(copySkills(request.skills()))
                .employerId(employerId)
                .status(JobStatus.OPEN)
                .build();

        Job saved = jobRepository.save(job);
        jobEventProducer.publishJobPosted(saved);
        return JobResponse.from(saved);
    }

    @Caching(evict = {
            @CacheEvict(value = JOB_CACHE, key = "#id"),
            @CacheEvict(value = OPEN_JOBS_CACHE, key = "'openJobs'")
    })
    @Transactional
    public JobResponse updateJob(Long id, JobRequest request, Long callerId, boolean isAdmin) {
        Job job = findJob(id);
        assertOwnerOrAdmin(job, callerId, isAdmin);

        job.setTitle(request.title());
        job.setDescription(request.description());
        job.setCompany(request.company());
        job.setLocation(request.location());
        job.setEmploymentType(request.employmentType());
        job.setMinSalary(request.minSalary());
        job.setMaxSalary(request.maxSalary());
        job.getSkills().clear();
        job.getSkills().addAll(copySkills(request.skills()));

        return JobResponse.from(jobRepository.save(job));
    }

    @Caching(evict = {
            @CacheEvict(value = JOB_CACHE, key = "#id"),
            @CacheEvict(value = OPEN_JOBS_CACHE, key = "'openJobs'")
    })
    @Transactional
    public void closeJob(Long id, Long callerId, boolean isAdmin) {
        Job job = findJob(id);
        assertOwnerOrAdmin(job, callerId, isAdmin);
        if (job.getStatus() == JobStatus.CLOSED) {
            return; // idempotent: closing twice does not emit a second event
        }
        job.setStatus(JobStatus.CLOSED);
        Job saved = jobRepository.save(job);
        jobEventProducer.publishJobClosed(saved);
    }

    @Caching(evict = {
            @CacheEvict(value = JOB_CACHE, key = "#id"),
            @CacheEvict(value = OPEN_JOBS_CACHE, key = "'openJobs'")
    })
    @Transactional
    public void deleteJob(Long id, Long callerId, boolean isAdmin) {
        Job job = findJob(id);
        assertOwnerOrAdmin(job, callerId, isAdmin);
        jobRepository.delete(job);
    }

    private Job findJob(Long id) {
        return jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Job not found with id: " + id));
    }

    private static List<String> copySkills(List<String> skills) {
        return skills == null ? new ArrayList<>() : new ArrayList<>(skills);
    }

    private void assertOwnerOrAdmin(Job job, Long callerId, boolean isAdmin) {
        if (!isAdmin && !job.getEmployerId().equals(callerId)) {
            throw new AccessDeniedOwnershipException("You do not own this job posting");
        }
    }
}
