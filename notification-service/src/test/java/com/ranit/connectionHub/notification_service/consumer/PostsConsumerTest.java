package com.ranit.connectionHub.notification_service.consumer;

import com.ranit.connectionHub.notification_service.entity.Notification;
import com.ranit.connectionHub.notification_service.entity.NotificationType;
import com.ranit.connectionHub.notification_service.service.NotificationService;
import com.ranit.connectionHub.postsService.event.PostCreated;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PostsConsumerTest {

    private final NotificationService notificationService = mock(NotificationService.class);
    private final PostsConsumer consumer = new PostsConsumer(notificationService);

    @Test
    void longPostsOnlyCarryAPreview() {
        PostCreated event = new PostCreated();
        event.setOwnerUserId(1L);
        event.setUserId(2L);
        event.setPostId(30L);
        event.setContent("x".repeat(3000));

        consumer.handlePostCreated(new ConsumerRecord<>("post_created_topic", 2, 41L, null, event));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationService).addNotification(saved.capture());
        Notification n = saved.getValue();
        assertThat(n.getMessage()).hasSizeLessThan(200).endsWith("…");
        assertThat(n.getType()).isEqualTo(NotificationType.POST_CREATED);
        assertThat(n.getUserId()).isEqualTo(2L);
        assertThat(n.getActorUserId()).isEqualTo(1L);
        assertThat(n.getPostId()).isEqualTo(30L);
        assertThat(n.getSourceTopic()).isEqualTo("post_created_topic");
        assertThat(n.getSourcePartition()).isEqualTo(2);
        assertThat(n.getSourceOffset()).isEqualTo(41L);
    }

    @Test
    void shortPostsAreKeptWhole() {
        assertThat(PostsConsumer.preview("  Hello world  ")).isEqualTo("Hello world");
        assertThat(PostsConsumer.preview(null)).isEmpty();
    }
}
