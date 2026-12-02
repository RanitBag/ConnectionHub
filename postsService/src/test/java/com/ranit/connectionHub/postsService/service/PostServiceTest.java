package com.ranit.connectionHub.postsService.service;

import com.ranit.connectionHub.postsService.auth.TestAuth;
import com.ranit.connectionHub.postsService.client.ConnectionsServiceClient;
import com.ranit.connectionHub.postsService.client.UploaderServiceClient;
import com.ranit.connectionHub.postsService.dto.PageResponse;
import com.ranit.connectionHub.postsService.dto.PersonDto;
import com.ranit.connectionHub.postsService.dto.PostCreateRequestDto;
import com.ranit.connectionHub.postsService.dto.PostDto;
import com.ranit.connectionHub.postsService.entity.Post;
import com.ranit.connectionHub.postsService.event.PostCreated;
import com.ranit.connectionHub.postsService.exception.BadRequestException;
import com.ranit.connectionHub.postsService.exception.ForbiddenException;
import com.ranit.connectionHub.postsService.repository.PostLikeRepository;
import com.ranit.connectionHub.postsService.repository.PostRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostServiceTest {

    private final PostRepository postRepository = mock(PostRepository.class);
    private final PostLikeRepository postLikeRepository = mock(PostLikeRepository.class);
    private final ConnectionsServiceClient connectionsClient = mock(ConnectionsServiceClient.class);
    private final UploaderServiceClient uploaderClient = mock(UploaderServiceClient.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<Long, PostCreated> kafka = mock(KafkaTemplate.class);

    private final PostService postService = new PostService(postRepository, postLikeRepository, new ModelMapper(),
            connectionsClient, kafka, uploaderClient, new PostImageValidator());

    @BeforeEach
    void login() {
        TestAuth.loginAs(1L);
        when(postRepository.save(any(Post.class))).thenAnswer(inv -> {
            Post p = inv.getArgument(0);
            p.setId(100L);
            return p;
        });
        when(connectionsClient.getFirstDegreeConnections(anyLong())).thenReturn(List.of());
    }

    @AfterEach
    void logout() {
        TestAuth.logout();
    }

    @Test
    void textOnlyPostSkipsTheUpload() {
        PostDto dto = postService.createPost(content("Hello"), null);

        assertThat(dto.getImageUrl()).isNull();
        assertThat(dto.getLikeCount()).isZero();
        verify(uploaderClient, never()).uploadFile(any());
    }

    @Test
    void imagePostIsValidatedThenUploaded() {
        when(uploaderClient.uploadFile(any())).thenReturn(ResponseEntity.ok("https://bucket.s3/img.png"));

        PostDto dto = postService.createPost(content("With image"),
                new MockMultipartFile("file", "a.png", "image/png", PostImageValidatorTest.PNG));

        assertThat(dto.getImageUrl()).isEqualTo("https://bucket.s3/img.png");
    }

    @Test
    void invalidImageIsRejectedBeforeUploading() {
        MockMultipartFile html = new MockMultipartFile("file", "a.png", "image/png", "<html>".getBytes());

        assertThatThrownBy(() -> postService.createPost(content("x"), html)).isInstanceOf(BadRequestException.class);
        verify(uploaderClient, never()).uploadFile(any());
        verify(postRepository, never()).save(any());
    }

    @Test
    void feedCoversMeAndMyConnectionsNewestFirstWithLikeInfo() {
        when(connectionsClient.getFirstDegreeConnections(1L)).thenReturn(List.of(person(2L), person(3L)));
        when(postRepository.findByUserIdIn(anyCollection(), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(post(11L, 2L), post(10L, 1L)), inv.getArgument(1), 2));
        when(postLikeRepository.countByPostIds(anyCollection())).thenReturn(List.of(likeCount(11L, 3L)));
        when(postLikeRepository.findLikedPostIds(eq(1L), anyCollection())).thenReturn(List.of(11L));

        PageResponse<PostDto> feed = postService.getFeed(0, 10);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> authors = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findByUserIdIn(authors.capture(), pageable.capture());
        assertThat(authors.getValue()).containsExactlyInAnyOrder(1L, 2L, 3L);
        assertThat(pageable.getValue().getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);

        assertThat(feed.totalElements()).isEqualTo(2);
        PostDto first = feed.content().get(0);
        assertThat(first.getId()).isEqualTo(11L);
        assertThat(first.getLikeCount()).isEqualTo(3);
        assertThat(first.isLikedByMe()).isTrue();
        PostDto second = feed.content().get(1);
        assertThat(second.getLikeCount()).isZero();
        assertThat(second.isLikedByMe()).isFalse();
    }

    @Test
    void deletingSomeoneElsesPostIsForbidden() {
        when(postRepository.findById(5L)).thenReturn(Optional.of(post(5L, 2L)));

        assertThatThrownBy(() -> postService.deletePost(5L))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("You can only delete your own posts");
        verify(postRepository, never()).delete(any());
        verify(postLikeRepository, never()).deleteAllByPostId(anyLong());
    }

    @Test
    void deletingMyPostAlsoDeletesItsLikes() {
        Post mine = post(5L, 1L);
        when(postRepository.findById(5L)).thenReturn(Optional.of(mine));

        postService.deletePost(5L);

        verify(postLikeRepository).deleteAllByPostId(5L);
        verify(postRepository).delete(mine);
    }

    private static PostCreateRequestDto content(String text) {
        PostCreateRequestDto dto = new PostCreateRequestDto();
        dto.setContent(text);
        return dto;
    }

    private static Post post(Long id, Long userId) {
        Post post = new Post();
        post.setId(id);
        post.setUserId(userId);
        post.setContent("post " + id);
        return post;
    }

    private static PersonDto person(Long userId) {
        PersonDto person = new PersonDto();
        person.setUserId(userId);
        return person;
    }

    private static PostLikeRepository.PostLikeCount likeCount(Long postId, Long count) {
        return new PostLikeRepository.PostLikeCount() {
            public Long getPostId() {
                return postId;
            }

            public Long getLikeCount() {
                return count;
            }
        };
    }
}
