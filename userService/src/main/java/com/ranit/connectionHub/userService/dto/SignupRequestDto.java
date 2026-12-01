package com.ranit.connectionHub.userService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class SignupRequestDto {
    @Schema(example = "Ranit Bag")
    private String name;

    @Schema(example = "ranit@example.com")
    private String email;

    @Schema(example = "pass1234")
    private String password;
}
