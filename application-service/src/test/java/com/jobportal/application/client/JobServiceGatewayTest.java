package com.jobportal.application.client;

import com.jobportal.application.exception.JobServiceUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Checks the fallback behaviour; thresholds themselves are Resilience4j configuration. */
@ExtendWith(MockitoExtension.class)
class JobServiceGatewayTest {

    @Mock
    private JobServiceClient jobServiceClient;

    @Test
    void openCircuitFailsFastWithServiceUnavailable() {
        JobServiceGateway gateway = new JobServiceGateway(jobServiceClient);
        CallNotPermittedException open =
                CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("jobService"));

        assertThatThrownBy(() -> gateway.getJobFallback(1L, open))
                .isInstanceOf(JobServiceUnavailableException.class)
                .hasCause(open);
    }

    @Test
    void exhaustedRetriesFailWithServiceUnavailable() {
        JobServiceGateway gateway = new JobServiceGateway(jobServiceClient);
        RuntimeException timeout = new RuntimeException(new SocketTimeoutException("Read timed out"));

        assertThatThrownBy(() -> gateway.getJobFallback(1L, timeout))
                .isInstanceOf(JobServiceUnavailableException.class);
    }
}
