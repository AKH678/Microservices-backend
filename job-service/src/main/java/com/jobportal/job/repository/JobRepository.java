package com.jobportal.job.repository;

import com.jobportal.job.model.Job;
import com.jobportal.job.model.JobStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JobRepository extends JpaRepository<Job, Long> {
    List<Job> findByStatus(JobStatus status);
    List<Job> findByEmployerId(Long employerId);
}
