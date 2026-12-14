package com.jobportal.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.config.server.EnableConfigServer;

/**
 * Centralised configuration for every microservice.
 *
 * Each service fetches {@code application.yml} (shared settings) plus
 * {@code <service-name>.yml} from this server at startup, so settings such as
 * datasource URLs, Kafka/Redis hosts, circuit-breaker thresholds and gateway
 * routes live in one place (the top-level {@code config-repo/} folder, or a Git
 * repository in production) instead of being copied into every service.
 */
@SpringBootApplication
@EnableConfigServer
public class ConfigServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConfigServerApplication.class, args);
    }
}
