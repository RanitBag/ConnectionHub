package com.ranit.connectionHub.postsService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class PostCreateRequestDto {
    @Schema(example = "Excited to share my new project!")
    private String content;
}
