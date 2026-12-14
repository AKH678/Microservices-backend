package com.jobportal.job.kafka;

import com.jobportal.job.dto.JobEvent;
import com.jobportal.job.model.Job;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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
        // Build the event now, while the entity is still attached, but send it only after the
        // database transaction commits, so consumers never hear about a job that was rolled back.
        JobEvent event = new JobEvent(job.getId(), job.getTitle(), job.getCompany(), job.getEmployerId(), eventType);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(event);
                }
            });
        } else {
            send(event);
        }
    }

    private void send(JobEvent event) {
        // Keyed by job id: all events for one job land on the same partition, preserving their order.
        kafkaTemplate.send(TOPIC, String.valueOf(event.jobId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish {} event for job {}", event.eventType(), event.jobId(), ex);
                    } else {
                        log.info("Published {} event for job {}", event.eventType(), event.jobId());
                    }
                });
    }
}
