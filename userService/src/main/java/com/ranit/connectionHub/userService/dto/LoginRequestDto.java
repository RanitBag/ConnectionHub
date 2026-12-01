package com.ranit.connectionHub.userService.dto;

import lombok.Data;

@Data
public class LoginRequestDto {
    private String email, password;
}
