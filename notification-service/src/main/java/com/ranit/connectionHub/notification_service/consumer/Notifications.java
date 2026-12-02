package com.ranit.connectionHub.notification_service.consumer;

import com.ranit.connectionHub.notification_service.entity.Notification;
import org.apache.kafka.clients.consumer.ConsumerRecord;

final class Notifications {

    private Notifications() {
    }

    /** A notification builder that remembers which Kafka message it came from (for de-duplication). */
    static Notification.NotificationBuilder fromRecord(ConsumerRecord<?, ?> record) {
        return Notification.builder()
                .sourceTopic(record.topic())
                .sourcePartition(record.partition())
                .sourceOffset(record.offset());
    }
}
