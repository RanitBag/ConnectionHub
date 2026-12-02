package com.ranit.connectionHub.userService.controller;

import com.ranit.connectionHub.userService.dto.PageResponse;
import com.ranit.connectionHub.userService.dto.PublicUserDto;
import com.ranit.connectionHub.userService.dto.UserDto;
import com.ranit.connectionHub.userService.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Profile endpoints. They sit under /core, which the API gateway protects with the JWT filter;
 * the gateway puts the authenticated user's ID in the X-User-Id header.
 */
@Tag(name = "Users", description = "Profiles and people search (JWT required)")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/core")
@RequiredArgsConstructor
public class UserProfileController {

    private final UserService userService;

    @Operation(summary = "Get my profile", description = "Profile of the logged-in user, taken from the JWT. Includes the email address.")
    @GetMapping("/me")
    public ResponseEntity<UserDto> getMyProfile(@Parameter(hidden = true) @RequestHeader("X-User-Id") Long userId) {
        return ResponseEntity.ok(userService.getCurrentUser(userId));
    }

    @Operation(summary = "Search people by name",
            description = "Case-insensitive partial match on the name, sorted by name. Use it to find someone's user ID before sending a connection request.")
    @GetMapping("/search")
    public ResponseEntity<PageResponse<PublicUserDto>> searchUsers(
            @Parameter(example = "ranit") @RequestParam(defaultValue = "") String name,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be 0 or greater") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "size must be between 1 and 50")
            @Max(value = 50, message = "size must be between 1 and 50") int size) {
        return ResponseEntity.ok(userService.searchByName(name, page, size));
    }

    @Operation(summary = "Get a user's public profile", description = "ID and name only; other users' email addresses are never returned.")
    @GetMapping("/{userId}")
    public ResponseEntity<PublicUserDto> getUserById(@PathVariable Long userId) {
        return ResponseEntity.ok(userService.getUserById(userId));
    }
}
