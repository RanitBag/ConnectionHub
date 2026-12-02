package com.ranit.connectionHub.postsService.repository;

import com.ranit.connectionHub.postsService.entity.Post;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;

public interface PostRepository extends JpaRepository<Post, Long> {

    Page<Post> findByUserId(Long userId, Pageable pageable);

    /** Feed: posts written by any of the given users, in one query. */
    Page<Post> findByUserIdIn(Collection<Long> userIds, Pageable pageable);
}
