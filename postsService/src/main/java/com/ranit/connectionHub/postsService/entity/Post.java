package com.ranit.connectionHub.postsService.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
// Feed and profile pages read a user's posts newest-first
@Table(indexes = @Index(name = "idx_post_user_created", columnList = "userId, createdAt"))
@Getter
@Setter
public class Post {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // LinkedIn allows posts up to 3000 characters (the default VARCHAR(255) rejected longer posts)
    @Column(nullable = false, length = 3000)
    private String content;

    private String imageUrl;

    @Column(nullable = false)
    private Long userId;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
