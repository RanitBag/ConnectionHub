package com.ranit.connectionHub.notification_service.controller;

import com.ranit.connectionHub.notification_service.dto.MarkedAsReadDto;
import com.ranit.connectionHub.notification_service.dto.NotificationDto;
import com.ranit.connectionHub.notification_service.dto.PageResponse;
import com.ranit.connectionHub.notification_service.dto.UnreadCountDto;
import com.ranit.connectionHub.notification_service.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The logged-in user's notifications. The API gateway verifies the JWT and passes the user's ID in the
 * X-User-Id header, so every endpoint only ever sees the caller's own notifications.
 */
@Tag(name = "Notifications", description = "Your notifications, unread count and read status")
@RestController
@RequestMapping("/core")
@RequiredArgsConstructor
public class NotificationController {

    private static final String SIZE_MESSAGE = "size must be between 1 and 50";

    private final NotificationService notificationService;

    @Operation(summary = "My notifications", description = "Newest first, paginated. Set unreadOnly=true for unread ones only.")
    @GetMapping
    public ResponseEntity<PageResponse<NotificationDto>> getMyNotifications(
            @Parameter(hidden = true) @RequestHeader("X-User-Id") Long userId,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be 0 or greater") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = SIZE_MESSAGE) @Max(value = 50, message = SIZE_MESSAGE) int size) {
        return ResponseEntity.ok(notificationService.getMyNotifications(userId, unreadOnly, page, size));
    }

    @Operation(summary = "Unread count", description = "For a notification bell badge.")
    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCountDto> getUnreadCount(@Parameter(hidden = true) @RequestHeader("X-User-Id") Long userId) {
        return ResponseEntity.ok(notificationService.getUnreadCount(userId));
    }

    @Operation(summary = "Mark a notification as read", description = "404 if it doesn't exist or isn't yours.")
    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<Void> markAsRead(@Parameter(hidden = true) @RequestHeader("X-User-Id") Long userId,
                                           @PathVariable Long notificationId) {
        notificationService.markAsRead(userId, notificationId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Mark all my notifications as read", description = "Returns how many were marked.")
    @PatchMapping("/read-all")
    public ResponseEntity<MarkedAsReadDto> markAllAsRead(@Parameter(hidden = true) @RequestHeader("X-User-Id") Long userId) {
        return ResponseEntity.ok(notificationService.markAllAsRead(userId));
    }
}
