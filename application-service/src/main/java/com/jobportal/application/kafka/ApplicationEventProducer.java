package com.jobportal.application.kafka;

import com.jobportal.application.dto.ApplicationEvent;
import com.jobportal.application.model.JobApplication;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ApplicationEventProducer {

    public static final String TOPIC = "application-events";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publishSubmitted(JobApplication app) {
        publish(app, "APPLICATION_SUBMITTED");
    }

    public void publishStatusUpdated(JobApplication app) {
        publish(app, "APPLICATION_STATUS_UPDATED");
    }

    private void publish(JobApplication app, String eventType) {
        ApplicationEvent event = new ApplicationEvent(
                app.getId(), app.getJobId(), app.getJobTitle(), app.getEmployerId(),
                app.getApplicantId(), eventType, app.getStatus().name());

        kafkaTemplate.send(TOPIC, String.valueOf(app.getId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish {} event for application {}", eventType, app.getId(), ex);
                    } else {
                        log.info("Published {} event for application {}", eventType, app.getId());
                    }
                });
    }
}
