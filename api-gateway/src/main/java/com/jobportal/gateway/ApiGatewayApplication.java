package com.jobportal.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * API Gateway - single entry point for all client traffic.
 * Resolves downstream services via Eureka, enforces JWT authentication
 * and coarse-grained role-based access control before requests are
 * proxied to Auth, Job, Application and Notification services.
 */
@SpringBootApplication
@EnableDiscoveryClient
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
