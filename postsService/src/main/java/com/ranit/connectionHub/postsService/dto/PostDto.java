package com.ranit.connectionHub.postsService.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PostDto {
    private Long id;
    private String content;
    /** S3 URL of the image, or null for a text-only post. */
    private String imageUrl;
    private Long userId;
    private LocalDateTime createdAt;
    private long likeCount;
    /** Whether the user making the request has liked this post. */
    private boolean likedByMe;
}
