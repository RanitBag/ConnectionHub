package com.ranit.connectionHub.notification_service.service;

import com.ranit.connectionHub.notification_service.dto.MarkedAsReadDto;
import com.ranit.connectionHub.notification_service.dto.NotificationDto;
import com.ranit.connectionHub.notification_service.dto.PageResponse;
import com.ranit.connectionHub.notification_service.dto.UnreadCountDto;
import com.ranit.connectionHub.notification_service.entity.Notification;
import com.ranit.connectionHub.notification_service.exception.ResourceNotFoundException;
import com.ranit.connectionHub.notification_service.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));

    private final NotificationRepository notificationRepository;

    /**
     * Stores a notification built from a Kafka message. Idempotent: if this exact message (topic,
     * partition, offset) was already stored, e.g. it was redelivered after a restart, it is skipped.
     *
     * @return whether a new notification was stored
     */
    public boolean addNotification(Notification notification) {
        if (notification.getSourceTopic() != null && notificationRepository.existsBySourceTopicAndSourcePartitionAndSourceOffset(
                notification.getSourceTopic(), notification.getSourcePartition(), notification.getSourceOffset())) {
            log.info("Skipping duplicate event {}-{}@{}", notification.getSourceTopic(),
                    notification.getSourcePartition(), notification.getSourceOffset());
            return false;
        }
        try {
            notificationRepository.save(notification);
        } catch (DataIntegrityViolationException e) {
            // Two deliveries of the same message raced past the check above; the unique constraint stopped the second
            log.info("Skipping duplicate event {}-{}@{} (unique constraint)", notification.getSourceTopic(),
                    notification.getSourcePartition(), notification.getSourceOffset());
            return false;
        }
        log.info("Stored {} notification for user {}", notification.getType(), notification.getUserId());
        return true;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> getMyNotifications(Long userId, boolean unreadOnly, int page, int size) {
        PageRequest pageRequest = PageRequest.of(page, size, NEWEST_FIRST);
        Page<Notification> notifications = unreadOnly
                ? notificationRepository.findByUserIdAndReadFalse(userId, pageRequest)
                : notificationRepository.findByUserId(userId, pageRequest);
        return PageResponse.of(notifications, notifications.map(NotificationService::toDto).getContent());
    }

    @Transactional(readOnly = true)
    public UnreadCountDto getUnreadCount(Long userId) {
        return new UnreadCountDto(notificationRepository.countByUserIdAndReadFalse(userId));
    }

    /** Someone else's notification is reported as not found, so its existence isn't revealed. */
    @Transactional
    public void markAsRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with ID: " + notificationId));
        notification.setRead(true);
    }

    @Transactional
    public MarkedAsReadDto markAllAsRead(Long userId) {
        return new MarkedAsReadDto(notificationRepository.markAllAsRead(userId));
    }

    static NotificationDto toDto(Notification n) {
        return new NotificationDto(n.getId(), n.getType(), n.getMessage(), n.getActorUserId(), n.getPostId(),
                n.isRead(), n.getCreatedAt());
    }
}
