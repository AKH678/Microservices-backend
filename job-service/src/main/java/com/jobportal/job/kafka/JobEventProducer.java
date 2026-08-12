package com.jobportal.job.kafka;

import com.jobportal.job.dto.JobEvent;
import com.jobportal.job.model.Job;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class JobEventProducer {

    public static final String TOPIC = "job-events";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publishJobPosted(Job job) {
        publish(job, "JOB_POSTED");
    }

    public void publishJobClosed(Job job) {
        publish(job, "JOB_CLOSED");
    }

    private void publish(Job job, String eventType) {
        JobEvent event = new JobEvent(job.getId(), job.getTitle(), job.getCompany(), job.getEmployerId(), eventType);
        kafkaTemplate.send(TOPIC, String.valueOf(job.getId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish {} event for job {}", eventType, job.getId(), ex);
                    } else {
                        log.info("Published {} event for job {}", eventType, job.getId());
                    }
                });
    }
}
