package com.jobportal.gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central JWT authentication + coarse role-based access control filter.
 *
 * Responsibilities:
 *  - Allows unauthenticated access to public endpoints (register/login, actuator health, GET job listings).
 *  - Validates the "Authorization: Bearer <token>" header on every other request.
 *  - Rejects requests with a missing/expired/invalid token (401).
 *  - Enforces which roles may perform write operations on protected resources (403 otherwise).
 *  - Always discards client-supplied X-User-* headers, so they cannot be spoofed.
 *  - On success, strips the raw Authorization header and injects trusted identity headers
 *    (X-User-Id, X-User-Email, X-User-Role) that downstream services use to build their
 *    Spring Security context, so JWT parsing only happens once, at the edge.
 */
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    @Value("${jwt.secret}")
    private String jwtSecret;

    /** Endpoints reachable without a token at all. */
    private static final List<String> OPEN_ENDPOINTS = List.of(
            "/api/auth/register",
            "/api/auth/login",
            "/actuator"
    );

    /** Endpoints that only require a *valid* token, GET is public regardless of role. */
    private static final List<String> PUBLIC_READ_PREFIXES = List.of(
            "/api/jobs"
    );

    /** path-prefix -> roles allowed to perform non-GET (write) operations. */
    private static final Map<String, List<String>> WRITE_ROLE_RULES = new LinkedHashMap<>();
    static {
        WRITE_ROLE_RULES.put("/api/jobs", List.of("EMPLOYER", "ADMIN"));
        WRITE_ROLE_RULES.put("/api/applications", List.of("JOB_SEEKER", "EMPLOYER", "ADMIN"));
    }

    /** Identity headers only the gateway may set; any client-supplied copies are discarded. */
    static final List<String> IDENTITY_HEADERS = List.of("X-User-Id", "X-User-Email", "X-User-Role");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // Strip client-supplied identity headers on EVERY request, including public ones,
        // so nobody can impersonate a user by sending X-User-Id / X-User-Role themselves.
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> IDENTITY_HEADERS.forEach(headers::remove))
                .build();
        ServerWebExchange sanitized = exchange.mutate().request(request).build();

        String path = request.getURI().getPath();
        HttpMethod method = request.getMethod();

        if (HttpMethod.OPTIONS.equals(method) || isOpenEndpoint(path) || isPublicRead(path, method)) {
            return chain.filter(sanitized);
        }

        String authHeader = request.getHeaders().getFirst("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return onError(sanitized, "Missing or invalid Authorization header", HttpStatus.UNAUTHORIZED);
        }

        String token = authHeader.substring(7);
        try {
            Claims claims = parseClaims(token);

            String userId = claims.getSubject();
            String email = claims.get("email", String.class);
            String role = claims.get("role", String.class);

            if (userId == null || role == null || role.isBlank()) {
                return onError(sanitized, "Token is missing required claims", HttpStatus.UNAUTHORIZED);
            }

            if (!isAuthorizedForWrite(method, path, role)) {
                return onError(sanitized, "Your role is not permitted to perform this action",
                        HttpStatus.FORBIDDEN);
            }

            ServerHttpRequest mutatedRequest = request.mutate()
                    .headers(headers -> headers.remove("Authorization"))
                    .header("X-User-Id", userId)
                    .header("X-User-Email", email == null ? "" : email)
                    .header("X-User-Role", role)
                    .build();

            return chain.filter(sanitized.mutate().request(mutatedRequest).build());
        } catch (JwtException | IllegalArgumentException ex) {
            return onError(sanitized, "Invalid or expired token", HttpStatus.UNAUTHORIZED);
        }
    }

    private Claims parseClaims(String token) {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.parserBuilder()
                .setSigningKey(key)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /** True when path is exactly the prefix or a sub-path of it ("/api/jobs" matches "/api/jobs/1", not "/api/jobsX"). */
    private static boolean matches(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    private boolean isOpenEndpoint(String path) {
        return OPEN_ENDPOINTS.stream().anyMatch(prefix -> matches(path, prefix));
    }

    private boolean isPublicRead(String path, HttpMethod method) {
        return HttpMethod.GET.equals(method) &&
                PUBLIC_READ_PREFIXES.stream().anyMatch(prefix -> matches(path, prefix));
    }

    private boolean isAuthorizedForWrite(HttpMethod method, String path, String role) {
        boolean isWrite = List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.DELETE, HttpMethod.PATCH)
                .contains(method);
        if (!isWrite) {
            return true;
        }
        for (Map.Entry<String, List<String>> rule : WRITE_ROLE_RULES.entrySet()) {
            if (matches(path, rule.getKey())) {
                return rule.getValue().contains(role);
            }
        }
        return true;
    }

    private Mono<Void> onError(ServerWebExchange exchange, String message, HttpStatus status) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().add("Content-Type", "application/json");
        byte[] bytes = ("{\"error\":\"" + message + "\"}").getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
    }

    @Override
    public int getOrder() {
        return -1;
    }
}
