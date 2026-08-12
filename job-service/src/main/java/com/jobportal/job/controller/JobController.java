package com.jobportal.job.controller;

import com.jobportal.job.dto.JobRequest;
import com.jobportal.job.dto.JobResponse;
import com.jobportal.job.service.JobService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
public class JobController {

    private final JobService jobService;

    @GetMapping
    public ResponseEntity<List<JobResponse>> getOpenJobs() {
        return ResponseEntity.ok(jobService.getOpenJobs());
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> getJob(@PathVariable Long id) {
        return ResponseEntity.ok(jobService.getJobById(id));
    }

    @GetMapping("/employer/{employerId}")
    public ResponseEntity<List<JobResponse>> getJobsByEmployer(@PathVariable Long employerId) {
        return ResponseEntity.ok(jobService.getJobsByEmployer(employerId));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('EMPLOYER', 'ADMIN')")
    public ResponseEntity<JobResponse> createJob(@Valid @RequestBody JobRequest request,
                                                  @RequestHeader("X-User-Id") Long employerId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jobService.createJob(request, employerId));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('EMPLOYER', 'ADMIN')")
    public ResponseEntity<JobResponse> updateJob(@PathVariable Long id,
                                                  @Valid @RequestBody JobRequest request,
                                                  @RequestHeader("X-User-Id") Long callerId,
                                                  @RequestHeader("X-User-Role") String role) {
        return ResponseEntity.ok(jobService.updateJob(id, request, callerId, "ADMIN".equals(role)));
    }

    @PatchMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('EMPLOYER', 'ADMIN')")
    public ResponseEntity<Void> closeJob(@PathVariable Long id,
                                          @RequestHeader("X-User-Id") Long callerId,
                                          @RequestHeader("X-User-Role") String role) {
        jobService.closeJob(id, callerId, "ADMIN".equals(role));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('EMPLOYER', 'ADMIN')")
    public ResponseEntity<Void> deleteJob(@PathVariable Long id,
                                           @RequestHeader("X-User-Id") Long callerId,
                                           @RequestHeader("X-User-Role") String role) {
        jobService.deleteJob(id, callerId, "ADMIN".equals(role));
        return ResponseEntity.noContent().build();
    }
}
