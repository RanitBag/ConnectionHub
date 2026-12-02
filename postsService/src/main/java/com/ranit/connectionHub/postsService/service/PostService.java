package com.ranit.connectionHub.postsService.service;

import com.ranit.connectionHub.postsService.auth.AuthContextHolder;
import com.ranit.connectionHub.postsService.client.ConnectionsServiceClient;
import com.ranit.connectionHub.postsService.client.UploaderServiceClient;
import com.ranit.connectionHub.postsService.dto.PageResponse;
import com.ranit.connectionHub.postsService.dto.PersonDto;
import com.ranit.connectionHub.postsService.dto.PostCreateRequestDto;
import com.ranit.connectionHub.postsService.dto.PostDto;
import com.ranit.connectionHub.postsService.entity.Post;
import com.ranit.connectionHub.postsService.event.PostCreated;
import com.ranit.connectionHub.postsService.exception.ForbiddenException;
import com.ranit.connectionHub.postsService.exception.ResourceNotFoundException;
import com.ranit.connectionHub.postsService.repository.PostLikeRepository;
import com.ranit.connectionHub.postsService.repository.PostRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PostService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));

    private final PostRepository postRepository;
    private final PostLikeRepository postLikeRepository;
    private final ModelMapper modelMapper;
    private final ConnectionsServiceClient connectionsServiceClient;
    private final KafkaTemplate<Long, PostCreated> postCreatedKafkaTemplate;
    private final UploaderServiceClient uploaderServiceClient;
    private final PostImageValidator imageValidator;

    /** Creates a post. The image is optional; when present it is validated, then uploaded to S3. */
    public PostDto createPost(PostCreateRequestDto postCreateRequestDto, MultipartFile file) {
        Long userId = AuthContextHolder.getCurrentUserId();
        log.info("Creating post for user with id: {}", userId);

        String imageUrl = null;
        if (file != null && !file.isEmpty()) {
            imageValidator.validate(file);
            imageUrl = uploaderServiceClient.uploadFile(file).getBody();
        }

        Post post = modelMapper.map(postCreateRequestDto, Post.class);
        post.setUserId(userId);
        post.setImageUrl(imageUrl);
        post = postRepository.save(post);

        List<PersonDto> personDtoList = connectionsServiceClient.getFirstDegreeConnections(userId);

        for (PersonDto person : personDtoList) { // send notification to each connection
            PostCreated postCreated = PostCreated.builder()
                    .postId(post.getId())
                    .content(post.getContent())
                    .userId(person.getUserId())
                    .ownerUserId(userId)
                    .build();
            postCreatedKafkaTemplate.send("post_created_topic", postCreated);
        }

        return toDtos(List.of(post), userId).get(0);
    }

    @Transactional(readOnly = true)
    public PostDto getPostById(Long postId) {
        log.info("Getting the post with ID: {}", postId);
        return toDtos(List.of(findPost(postId)), AuthContextHolder.getCurrentUserId()).get(0);
    }

    @Transactional(readOnly = true)
    public PageResponse<PostDto> getAllPostsOfUser(Long userId, int page, int size) {
        log.info("Getting posts of user with ID: {} (page {}, size {})", userId, page, size);
        Page<Post> posts = postRepository.findByUserId(userId, PageRequest.of(page, size, NEWEST_FIRST));
        return PageResponse.of(posts, toDtos(posts.getContent(), AuthContextHolder.getCurrentUserId()));
    }

    /**
     * Home feed: the newest posts of the current user's first-degree connections (from the connections
     * service / Neo4j) and the user's own posts, fetched in a single paginated query.
     */
    @Transactional(readOnly = true)
    public PageResponse<PostDto> getFeed(int page, int size) {
        Long userId = AuthContextHolder.getCurrentUserId();
        Set<Long> authorIds = new LinkedHashSet<>();
        authorIds.add(userId);
        connectionsServiceClient.getFirstDegreeConnections(userId)
                .forEach(person -> authorIds.add(person.getUserId()));
        log.info("Building feed for user {} from {} authors (page {}, size {})", userId, authorIds.size(), page, size);

        Page<Post> posts = postRepository.findByUserIdIn(authorIds, PageRequest.of(page, size, NEWEST_FIRST));
        return PageResponse.of(posts, toDtos(posts.getContent(), userId));
    }

    /** Only the author may delete a post (403 otherwise). Its likes are deleted with it. */
    @Transactional
    public void deletePost(Long postId) {
        Long userId = AuthContextHolder.getCurrentUserId();
        Post post = findPost(postId);
        if (!post.getUserId().equals(userId)) {
            throw new ForbiddenException("You can only delete your own posts");
        }
        postLikeRepository.deleteAllByPostId(postId);
        postRepository.delete(post);
        // The image stays in S3; cleaning up orphaned images would be a separate (async) job
        log.info("User {} deleted post {}", userId, postId);
    }

    private Post findPost(Long postId) {
        return postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Post not found with ID: " + postId));
    }

    /** Maps posts to DTOs with like counts and "liked by me", using two queries for the whole list. */
    private List<PostDto> toDtos(List<Post> posts, Long currentUserId) {
        if (posts.isEmpty()) {
            return List.of();
        }
        List<Long> postIds = posts.stream().map(Post::getId).toList();
        Map<Long, Long> likeCounts = postLikeRepository.countByPostIds(postIds).stream()
                .collect(Collectors.toMap(PostLikeRepository.PostLikeCount::getPostId,
                        PostLikeRepository.PostLikeCount::getLikeCount));
        Set<Long> likedByMe = currentUserId == null ? Set.of()
                : new HashSet<>(postLikeRepository.findLikedPostIds(currentUserId, postIds));

        return posts.stream().map(post -> {
            PostDto dto = modelMapper.map(post, PostDto.class);
            dto.setLikeCount(likeCounts.getOrDefault(post.getId(), 0L));
            dto.setLikedByMe(likedByMe.contains(post.getId()));
            return dto;
        }).toList();
    }
}
