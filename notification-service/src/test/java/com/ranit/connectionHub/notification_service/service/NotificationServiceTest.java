package com.ranit.connectionHub.notification_service.service;

import com.ranit.connectionHub.notification_service.dto.NotificationDto;
import com.ranit.connectionHub.notification_service.dto.PageResponse;
import com.ranit.connectionHub.notification_service.entity.Notification;
import com.ranit.connectionHub.notification_service.entity.NotificationType;
import com.ranit.connectionHub.notification_service.exception.ResourceNotFoundException;
import com.ranit.connectionHub.notification_service.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceTest {

    private final NotificationRepository repo = mock(NotificationRepository.class);
    private final NotificationService service = new NotificationService(repo);

    @Test
    void storesANewEvent() {
        assertThat(service.addNotification(fromKafka("post_liked_topic", 0, 7L))).isTrue();
        verify(repo).save(any());
    }

    @Test
    void skipsAnEventThatWasAlreadyStored() {
        when(repo.existsBySourceTopicAndSourcePartitionAndSourceOffset("post_liked_topic", 0, 7L)).thenReturn(true);

        assertThat(service.addNotification(fromKafka("post_liked_topic", 0, 7L))).isFalse();
        verify(repo, never()).save(any());
    }

    @Test
    void skipsADuplicateThatRacedPastTheCheck() {
        when(repo.save(any())).thenThrow(new DataIntegrityViolationException("uk_notification_source"));

        assertThat(service.addNotification(fromKafka("post_liked_topic", 0, 7L))).isFalse();
    }

    @Test
    void markingSomeoneElsesNotificationIsNotFound() {
        when(repo.findByIdAndUserId(5L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markAsRead(1L, 5L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Notification not found with ID: 5");
    }

    @Test
    void markingMyNotificationSetsItRead() {
        Notification mine = fromKafka("t", 0, 1L);
        when(repo.findByIdAndUserId(5L, 1L)).thenReturn(Optional.of(mine));

        service.markAsRead(1L, 5L);

        assertThat(mine.isRead()).isTrue();
    }

    @Test
    void unreadOnlyUsesTheUnreadQuery() {
        Notification n = fromKafka("t", 0, 1L);
        n.setId(9L);
        when(repo.findByUserIdAndReadFalse(eq(1L), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(n), inv.getArgument(1), 1));

        PageResponse<NotificationDto> page = service.getMyNotifications(1L, true, 0, 10);

        assertThat(page.content()).extracting(NotificationDto::id).containsExactly(9L);
        assertThat(page.content().get(0).type()).isEqualTo(NotificationType.POST_LIKED);
        verify(repo, never()).findByUserId(any(), any());
    }

    @Test
    void markAllReportsHowManyWereMarked() {
        when(repo.markAllAsRead(1L)).thenReturn(3);

        assertThat(service.markAllAsRead(1L).markedAsRead()).isEqualTo(3);
    }

    private static Notification fromKafka(String topic, int partition, long offset) {
        return Notification.builder().userId(1L).type(NotificationType.POST_LIKED).message("m")
                .sourceTopic(topic).sourcePartition(partition).sourceOffset(offset).build();
    }
}
