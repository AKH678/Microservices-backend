package com.jobportal.job.config;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.jobportal.job.dto.JobResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;
import java.util.List;

/**
 * Caches job listings and job detail lookups in Redis (cache-aside via @Cacheable) to cut
 * database load on the hottest read path. Writes evict the affected entries; the TTL bounds
 * staleness if an eviction is ever missed.
 *
 * Each cache gets a serializer bound to its exact Java type. A generic Object serializer with
 * default typing cannot round-trip records (they are final, so no type id is written) or the
 * immutable lists returned by Stream.toList(), and fails with ClassCastException on a cache hit.
 */
@Configuration
@EnableCaching
public class RedisConfig {

    public static final String JOB_CACHE = "job";
    public static final String OPEN_JOBS_CACHE = "jobsList";

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory,
                                          @Value("${cache.jobs-ttl-minutes:10}") long ttlMinutes) {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        JavaType jobType = mapper.getTypeFactory().constructType(JobResponse.class);
        JavaType jobListType = mapper.getTypeFactory().constructCollectionType(List.class, JobResponse.class);

        RedisCacheConfiguration base = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(ttlMinutes))
                .disableCachingNullValues();

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(base)
                .enableStatistics() // hit/miss counters for the Grafana cache-hit-ratio panel
                .withCacheConfiguration(JOB_CACHE, base.serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(
                                new Jackson2JsonRedisSerializer<>(mapper, jobType))))
                .withCacheConfiguration(OPEN_JOBS_CACHE, base.serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(
                                new Jackson2JsonRedisSerializer<>(mapper, jobListType))))
                .build();
    }
}
