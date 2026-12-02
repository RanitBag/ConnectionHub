package com.ranit.connectionHub.notification_service.consumer;

import com.ranit.connectionHub.ConnectionsService.event.ConnectionRequestAcceptedEvent;
import com.ranit.connectionHub.ConnectionsService.event.ConnectionRequestSentEvent;
import com.ranit.connectionHub.notification_service.entity.NotificationType;
import com.ranit.connectionHub.notification_service.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConnectionsConsumer {

    private final NotificationService notificationService;

    @KafkaListener(topics = "connection_request_sent_topic")
    public void handleConnectionRequestSent(ConsumerRecord<Long, ConnectionRequestSentEvent> record) {
        ConnectionRequestSentEvent event = record.value();
        log.info("handleConnectionRequestSent: {}", event);
        notificationService.addNotification(Notifications.fromRecord(record)
                .type(NotificationType.CONNECTION_REQUEST_RECEIVED)
                .userId(event.getReceiverId())
                .actorUserId(event.getSenderId())
                .message(String.format("%s (user id: %d) sent you a connection request", event.getSenderName(), event.getSenderId()))
                .build());
    }

    @KafkaListener(topics = "connection_request_accepted_topic")
    public void handleConnectionRequestAccepted(ConsumerRecord<Long, ConnectionRequestAcceptedEvent> record) {
        ConnectionRequestAcceptedEvent event = record.value();
        log.info("handleConnectionRequestAccepted: {}", event);
        notificationService.addNotification(Notifications.fromRecord(record)
                .type(NotificationType.CONNECTION_REQUEST_ACCEPTED)
                .userId(event.getSenderId())
                .actorUserId(event.getAccepterId())
                .message(String.format("%s (user id: %d) accepted your connection request", event.getAccepterName(), event.getAccepterId()))
                .build());
    }
}
