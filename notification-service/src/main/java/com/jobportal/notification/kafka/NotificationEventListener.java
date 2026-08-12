package com.jobportal.notification.kafka;

import com.jobportal.notification.dto.ApplicationEvent;
import com.jobportal.notification.dto.JobEvent;
import com.jobportal.notification.model.Notification;
import com.jobportal.notification.model.NotificationType;
import com.jobportal.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Asynchronously turns domain events published by Job and Application
 * services into persisted, per-user notifications - decoupling those
 * services from notification delivery concerns entirely.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private final NotificationRepository notificationRepository;

    @KafkaListener(topics = "job-events", groupId = "${spring.kafka.consumer.group-id}")
    public void handleJobEvent(JobEvent event) {
        log.info("Received job event: {}", event);

        String message = switch (event.eventType()) {
            case "JOB_POSTED" -> "Your job \"" + event.title() + "\" at " + event.company() + " is now live.";
            case "JOB_CLOSED" -> "Your job \"" + event.title() + "\" has been closed.";
            default -> "Update on your job \"" + event.title() + "\".";
        };

        NotificationType type = "JOB_CLOSED".equals(event.eventType())
                ? NotificationType.JOB_CLOSED
                : NotificationType.JOB_POSTED;

        notificationRepository.save(Notification.builder()
                .userId(event.employerId())
                .title("Job Update")
                .message(message)
                .type(type)
                .build());
    }

    @KafkaListener(topics = "application-events", groupId = "${spring.kafka.consumer.group-id}")
    public void handleApplicationEvent(ApplicationEvent event) {
        log.info("Received application event: {}", event);

        if ("APPLICATION_SUBMITTED".equals(event.eventType())) {
            notificationRepository.save(Notification.builder()
                    .userId(event.employerId())
                    .title("New Application")
                    .message("You have a new applicant for \"" + event.jobTitle() + "\".")
                    .type(NotificationType.APPLICATION_SUBMITTED)
                    .build());
        } else if ("APPLICATION_STATUS_UPDATED".equals(event.eventType())) {
            notificationRepository.save(Notification.builder()
                    .userId(event.applicantId())
                    .title("Application Status Updated")
                    .message("Your application for \"" + event.jobTitle() + "\" is now " + event.status() + ".")
                    .type(NotificationType.APPLICATION_STATUS_UPDATED)
                    .build());
        }
    }
}
