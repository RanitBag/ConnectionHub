package com.ranit.connectionHub.postsService.controller;

import com.ranit.connectionHub.postsService.client.ConnectionsServiceClient;
import com.ranit.connectionHub.postsService.client.UploaderServiceClient;
import com.ranit.connectionHub.postsService.dto.PageResponse;
import com.ranit.connectionHub.postsService.dto.PostDto;
import com.ranit.connectionHub.postsService.exception.ForbiddenException;
import com.ranit.connectionHub.postsService.service.PostLikeService;
import com.ranit.connectionHub.postsService.service.PostService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {PostController.class, PostLikesController.class})
class PostControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PostService postService;
    @MockBean
    private PostLikeService postLikeService;
    // Feign clients are registered by @EnableFeignClients; mock them so the web slice starts
    @MockBean
    private ConnectionsServiceClient connectionsServiceClient;
    @MockBean
    private UploaderServiceClient uploaderServiceClient;

    @Test
    void textOnlyPostIsAccepted() throws Exception {
        PostDto created = new PostDto();
        created.setId(1L);
        created.setContent("Hello");
        when(postService.createPost(any(), isNull())).thenReturn(created);

        mockMvc.perform(multipart("/core").file(jsonPart("{\"content\":\"Hello\"}")).header("X-User-Id", "1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("Hello"))
                .andExpect(jsonPath("$.imageUrl").doesNotExist());
        verify(postService).createPost(any(), isNull());
    }

    @Test
    void blankContentIsRejected() throws Exception {
        mockMvc.perform(multipart("/core").file(jsonPart("{\"content\":\"  \"}")).header("X-User-Id", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("content: Post content is required"));
        verifyNoInteractions(postService);
    }

    @Test
    void contentOver3000CharactersIsRejected() throws Exception {
        String tooLong = "a".repeat(3001);
        mockMvc.perform(multipart("/core").file(jsonPart("{\"content\":\"" + tooLong + "\"}")).header("X-User-Id", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("content: Post content must be at most 3000 characters"));
    }

    @Test
    void jsonPartSentAsOctetStreamStillWorks() throws Exception {
        when(postService.createPost(any(), isNull())).thenReturn(new PostDto());
        MockMultipartFile octet = new MockMultipartFile("post", "", "application/octet-stream", "{\"content\":\"Hi\"}".getBytes());

        mockMvc.perform(multipart("/core").file(octet).header("X-User-Id", "1"))
                .andExpect(status().isCreated());
    }

    @Test
    void feedReturnsAPage() throws Exception {
        PostDto post = new PostDto();
        post.setId(7L);
        post.setLikeCount(2);
        post.setLikedByMe(true);
        when(postService.getFeed(0, 10)).thenReturn(new PageResponse<>(List.of(post), 0, 10, 1, 1));

        mockMvc.perform(get("/core/feed").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.content[0].likeCount").value(2))
                .andExpect(jsonPath("$.content[0].likedByMe").value(true))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void feedRejectsAnOutOfRangePageSize() throws Exception {
        mockMvc.perform(get("/core/feed").param("size", "500").header("X-User-Id", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("size must be between 1 and 50"));
        verifyNoInteractions(postService);
    }

    @Test
    void deletingSomeoneElsesPostReturns403() throws Exception {
        doThrow(new ForbiddenException("You can only delete your own posts")).when(postService).deletePost(5L);

        mockMvc.perform(delete("/core/5").header("X-User-Id", "1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("You can only delete your own posts"));
    }

    @Test
    void deletingMyPostReturns204() throws Exception {
        mockMvc.perform(delete("/core/5").header("X-User-Id", "1"))
                .andExpect(status().isNoContent());
        verify(postService).deletePost(5L);
    }

    @Test
    void userPostsArePaginated() throws Exception {
        when(postService.getAllPostsOfUser(3L, 1, 5)).thenReturn(new PageResponse<>(List.of(), 1, 5, 5, 1));

        mockMvc.perform(get("/core/users/3/allPosts").param("page", "1").param("size", "5").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(5));
    }

    private static MockMultipartFile jsonPart(String json) {
        return new MockMultipartFile("post", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes());
    }
}
