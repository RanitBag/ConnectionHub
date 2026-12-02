package com.ranit.connectionHub.notification_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(
        indexes = {
                // "my notifications, newest first" and the unread count
                @Index(name = "idx_notification_user_created", columnList = "userId, createdAt"),
                @Index(name = "idx_notification_user_read", columnList = "userId, is_read")
        },
        // Kafka delivers at-least-once: the same message (topic, partition, offset) is stored only once
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_source",
                columnNames = {"sourceTopic", "sourcePartition", "sourceOffset"}))
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Who receives the notification. */
    private Long userId;

    @Column(length = 1000)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private NotificationType type;

    /** Who triggered it (liked, posted, sent or accepted the request). */
    private Long actorUserId;

    /** The related post, for post notifications. */
    private Long postId;

    @Builder.Default
    @ColumnDefault("false")
    @Column(name = "is_read", nullable = false)
    private boolean read = false;

    @CreationTimestamp
    private LocalDateTime createdAt;

    // Where the event came from, used to ignore redelivered Kafka messages
    private String sourceTopic;
    private Integer sourcePartition;
    private Long sourceOffset;
}
