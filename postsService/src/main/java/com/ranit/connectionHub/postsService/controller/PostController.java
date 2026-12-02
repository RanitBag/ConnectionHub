package com.ranit.connectionHub.postsService.controller;

import com.ranit.connectionHub.postsService.dto.PageResponse;
import com.ranit.connectionHub.postsService.dto.PostCreateRequestDto;
import com.ranit.connectionHub.postsService.dto.PostDto;
import com.ranit.connectionHub.postsService.service.PostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Posts", description = "Create, read and delete posts; the home feed")
@RestController
@RequiredArgsConstructor
@RequestMapping("/core")
public class PostController {

    private static final String PAGE_MESSAGE = "page must be 0 or greater";
    private static final String SIZE_MESSAGE = "size must be between 1 and 50";

    private final PostService postService;

    @Operation(summary = "Create a post (image optional)",
            description = "Text up to 3000 characters. The optional image (JPEG, PNG, GIF or WebP, max 5 MB) is uploaded to AWS S3 "
                    + "through the uploader service. Connections are notified through a post-created Kafka event.")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<PostDto> createPost(@Valid @RequestPart("post") PostCreateRequestDto postCreateRequestDto,
                                              @RequestPart(value = "file", required = false) MultipartFile file) {
        PostDto postDto = postService.createPost(postCreateRequestDto, file);
        return new ResponseEntity<>(postDto, HttpStatus.CREATED);
    }

    @Operation(summary = "My feed",
            description = "Newest posts from your connections and yourself. The posts service asks the connections service "
                    + "(Neo4j) for your connections, then loads their posts in one paginated query.")
    @GetMapping("/feed")
    public ResponseEntity<PageResponse<PostDto>> getFeed(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = PAGE_MESSAGE) int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = SIZE_MESSAGE) @Max(value = 50, message = SIZE_MESSAGE) int size) {
        return ResponseEntity.ok(postService.getFeed(page, size));
    }

    @Operation(summary = "Get a post by ID", description = "Includes the like count and whether you liked it.")
    @GetMapping("/{postId}")
    public ResponseEntity<PostDto> getPost(@PathVariable Long postId) {
        return ResponseEntity.ok(postService.getPostById(postId));
    }

    @Operation(summary = "Delete your post", description = "Only the author can delete a post; anyone else gets 403 Forbidden.")
    @DeleteMapping("/{postId}")
    public ResponseEntity<Void> deletePost(@PathVariable Long postId) {
        postService.deletePost(postId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "List a user's posts", description = "Newest first, paginated.")
    @GetMapping("/users/{userId}/allPosts")
    public ResponseEntity<PageResponse<PostDto>> getAllPostsOfUser(
            @Parameter(example = "1") @PathVariable Long userId,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = PAGE_MESSAGE) int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = SIZE_MESSAGE) @Max(value = 50, message = SIZE_MESSAGE) int size) {
        return ResponseEntity.ok(postService.getAllPostsOfUser(userId, page, size));
    }
}
