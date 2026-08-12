package com.jobportal.application.client;

import com.jobportal.application.dto.JobDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Declarative REST client resolved through Eureka ("job-service" is the
 * registered application name) to synchronously validate a job before
 * accepting an application against it.
 */
@FeignClient(name = "job-service")
public interface JobServiceClient {

    @GetMapping("/api/jobs/{id}")
    JobDto getJobById(@PathVariable("id") Long id);
}
