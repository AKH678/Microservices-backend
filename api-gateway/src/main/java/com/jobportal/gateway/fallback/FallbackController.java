package com.jobportal.gateway.fallback;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;

/**
 * Target of the gateway's CircuitBreaker route filters (fallbackUri: forward:/fallback/{service}).
 * When a downstream service is down, slow or its circuit is OPEN, the client gets a fast,
 * consistent 503 instead of waiting for a timeout or seeing a raw gateway error.
 */
@RestController
@RequestMapping("/fallback")
public class FallbackController {

    @RequestMapping("/{service}")
    public Mono<ResponseEntity<Map<String, Object>>> fallback(@PathVariable("service") String service) {
        Map<String, Object> body = Map.of(
                "error", service + " is temporarily unavailable. Please try again shortly.",
                "service", service,
                "timestamp", Instant.now().toString());
        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body));
    }
}
