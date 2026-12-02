package com.ranit.connectionHub.notification_service.consumer;

import com.ranit.connectionHub.notification_service.entity.Notification;
import com.ranit.connectionHub.notification_service.entity.NotificationType;
import com.ranit.connectionHub.notification_service.service.NotificationService;
import com.ranit.connectionHub.postsService.event.PostCreated;
import com.ranit.connectionHub.postsService.event.PostLiked;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class PostsConsumer {

    /** Posts can be 3000 characters; the notification only carries a short preview. */
    static final int PREVIEW_LENGTH = 100;

    private final NotificationService notificationService;

    @KafkaListener(topics = "post_created_topic")
    public void handlePostCreated(ConsumerRecord<Long, PostCreated> record) {
        PostCreated postCreated = record.value();
        log.info("handlePostCreated: {}", postCreated);
        notificationService.addNotification(Notifications.fromRecord(record)
                .type(NotificationType.POST_CREATED)
                .userId(postCreated.getUserId())
                .actorUserId(postCreated.getOwnerUserId())
                .postId(postCreated.getPostId())
                .message(String.format("Your connection with id: %d has created a post: %s",
                        postCreated.getOwnerUserId(), preview(postCreated.getContent())))
                .build());
    }

    @KafkaListener(topics = "post_liked_topic")
    public void handlePostLiked(ConsumerRecord<Long, PostLiked> record) {
        PostLiked postLiked = record.value();
        log.info("handlePostLiked: {}", postLiked);
        notificationService.addNotification(Notifications.fromRecord(record)
                .type(NotificationType.POST_LIKED)
                .userId(postLiked.getOwnerUserId())
                .actorUserId(postLiked.getLikedByUserId())
                .postId(postLiked.getPostId())
                .message(String.format("User with id: %d has liked your post with id: %d",
                        postLiked.getLikedByUserId(), postLiked.getPostId()))
                .build());
    }

    static String preview(String content) {
        if (content == null) {
            return "";
        }
        String text = content.strip();
        return text.length() <= PREVIEW_LENGTH ? text : text.substring(0, PREVIEW_LENGTH).stripTrailing() + "…";
    }
}
