package com.ranit.connectionHub.userService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequestDto {
    @Schema(example = "ranit@example.com")
    @NotBlank(message = "Email is required")
    private String email;

    @Schema(example = "pass1234")
    @NotBlank(message = "Password is required")
    private String password;
}
