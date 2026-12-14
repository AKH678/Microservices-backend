package com.jobportal.application.controller;

import com.jobportal.application.dto.ApplicationResponse;
import com.jobportal.application.dto.ApplyRequest;
import com.jobportal.application.dto.StatusUpdateRequest;
import com.jobportal.application.service.ApplicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationController {

    private final ApplicationService applicationService;

    @PostMapping
    @PreAuthorize("hasRole('JOB_SEEKER')")
    public ResponseEntity<ApplicationResponse> apply(@Valid @RequestBody ApplyRequest request,
                                                       @RequestHeader("X-User-Id") Long applicantId,
                                                       @RequestHeader(value = "X-User-Email", required = false) String applicantEmail) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(applicationService.apply(request, applicantId, applicantEmail));
    }

    @GetMapping("/my")
    public ResponseEntity<List<ApplicationResponse>> myApplications(@RequestHeader("X-User-Id") Long applicantId) {
        return ResponseEntity.ok(applicationService.getMyApplications(applicantId));
    }

    @GetMapping("/job/{jobId}")
    @PreAuthorize("hasAnyRole('EMPLOYER', 'ADMIN')")
    public ResponseEntity<List<ApplicationResponse>> applicationsForJob(@PathVariable Long jobId,
                                                                         @RequestHeader("X-User-Id") Long callerId,
                                                                         @RequestHeader("X-User-Role") String role) {
        return ResponseEntity.ok(applicationService.getApplicationsForJob(jobId, callerId, "ADMIN".equals(role)));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('EMPLOYER', 'ADMIN')")
    public ResponseEntity<ApplicationResponse> updateStatus(@PathVariable Long id,
                                                              @Valid @RequestBody StatusUpdateRequest request,
                                                              @RequestHeader("X-User-Id") Long callerId,
                                                              @RequestHeader("X-User-Role") String role) {
        return ResponseEntity.ok(applicationService.updateStatus(id, request.status(), callerId, "ADMIN".equals(role)));
    }
}
