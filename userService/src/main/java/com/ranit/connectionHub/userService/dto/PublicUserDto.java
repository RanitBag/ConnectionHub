package com.ranit.connectionHub.userService.dto;

import lombok.Data;

/** What other users may see about a user: no email address. */
@Data
public class PublicUserDto {
    private Long id;
    private String name;
}
