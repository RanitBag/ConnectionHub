package com.ranit.connectionHub.notification_service.dto;

import com.ranit.connectionHub.notification_service.entity.NotificationType;

import java.time.LocalDateTime;

public record NotificationDto(Long id, NotificationType type, String message, Long actorUserId, Long postId,
                              boolean read, LocalDateTime createdAt) {
}
