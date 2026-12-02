package com.ranit.connectionHub.postsService.repository;

import com.ranit.connectionHub.postsService.entity.PostLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface PostLikeRepository extends JpaRepository<PostLike, Long> {

    boolean existsByUserIdAndPostId(Long userId, Long postId);

    void deleteByUserIdAndPostId(Long userId, Long postId);

    @Modifying
    @Query("delete from PostLike pl where pl.postId = :postId")
    void deleteAllByPostId(@Param("postId") Long postId);

    /** Like counts for a whole page of posts in one query (avoids one count query per post). */
    @Query("select pl.postId as postId, count(pl) as likeCount from PostLike pl " +
            "where pl.postId in :postIds group by pl.postId")
    List<PostLikeCount> countByPostIds(@Param("postIds") Collection<Long> postIds);

    /** Which of these posts the given user has liked, in one query. */
    @Query("select pl.postId from PostLike pl where pl.userId = :userId and pl.postId in :postIds")
    List<Long> findLikedPostIds(@Param("userId") Long userId, @Param("postIds") Collection<Long> postIds);

    interface PostLikeCount {
        Long getPostId();

        Long getLikeCount();
    }
}
