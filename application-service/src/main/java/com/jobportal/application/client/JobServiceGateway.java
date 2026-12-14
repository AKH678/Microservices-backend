package com.jobportal.application.client;

import com.jobportal.application.dto.JobDto;
import com.jobportal.application.exception.JobServiceUnavailableException;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Resilient wrapper around the Feign call to job-service.
 *
 * Call order: Retry (outer) -> CircuitBreaker (inner) -> Feign.
 *  - Timeouts, connection errors and 5xx are retried up to 3 times with exponential backoff,
 *    and each failure is recorded by the "jobService" circuit breaker.
 *  - When >= 50% of the last 10 calls fail, the circuit OPENS: calls fail immediately with
 *    CallNotPermittedException for 15 s instead of piling up threads on a sick service, then
 *    a few trial calls (HALF_OPEN) decide whether to close it again.
 *  - 4xx responses (e.g. 404 job not found) are neither retried nor counted as failures.
 * Thresholds live in config-repo/application-service.yml.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JobServiceGateway {

    static final String JOB_SERVICE = "jobService";

    private final JobServiceClient jobServiceClient;

    @Retry(name = JOB_SERVICE, fallbackMethod = "getJobFallback")
    @CircuitBreaker(name = JOB_SERVICE)
    public JobDto getJob(Long jobId) {
        return jobServiceClient.getJobById(jobId);
    }

    /**
     * Runs once retries are exhausted or the circuit is open. Applying needs a confirmed OPEN
     * job, so there is no safe cached answer: fail fast with a clear 503. Client errors from
     * job-service (404 etc.) are passed through unchanged.
     */
    JobDto getJobFallback(Long jobId, Throwable ex) {
        if (ex instanceof FeignException.FeignClientException clientError) {
            throw clientError;
        }
        log.warn("job-service unavailable while validating job {}: {}", jobId, ex.toString());
        throw new JobServiceUnavailableException("Job service is temporarily unavailable. Please try again shortly.", ex);
    }
}
