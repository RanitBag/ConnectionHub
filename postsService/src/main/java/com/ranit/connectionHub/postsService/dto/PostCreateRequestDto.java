package com.ranit.connectionHub.postsService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PostCreateRequestDto {
    @Schema(example = "Excited to share my new project!", maxLength = 3000)
    @NotBlank(message = "Post content is required")
    @Size(max = 3000, message = "Post content must be at most 3000 characters")
    private String content;
}
