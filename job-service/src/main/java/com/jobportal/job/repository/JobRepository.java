package com.jobportal.job.repository;

import com.jobportal.job.model.Job;
import com.jobportal.job.model.JobStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JobRepository extends JpaRepository<Job, Long> {

    /** Fetches skills in the same query (avoids one extra SELECT per job, the N+1 problem). */
    @EntityGraph(attributePaths = "skills")
    List<Job> findByStatusOrderByCreatedAtDesc(JobStatus status);

    @EntityGraph(attributePaths = "skills")
    List<Job> findByEmployerIdOrderByCreatedAtDesc(Long employerId);
}
