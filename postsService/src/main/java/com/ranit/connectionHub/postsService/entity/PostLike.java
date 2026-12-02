package com.ranit.connectionHub.postsService.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;


@Entity
@Getter
@Setter
@Table(name = "post_likes",
        // One like per user per post, enforced by the database too (not only by the service check)
        uniqueConstraints = @UniqueConstraint(name = "uk_post_likes_user_post", columnNames = {"userId", "postId"}),
        indexes = @Index(name = "idx_post_likes_post", columnList = "postId"))
public class PostLike {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long postId;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
