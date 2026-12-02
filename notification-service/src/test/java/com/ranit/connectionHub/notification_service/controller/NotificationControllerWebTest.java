package com.ranit.connectionHub.notification_service.controller;

import com.ranit.connectionHub.notification_service.dto.MarkedAsReadDto;
import com.ranit.connectionHub.notification_service.dto.NotificationDto;
import com.ranit.connectionHub.notification_service.dto.PageResponse;
import com.ranit.connectionHub.notification_service.dto.UnreadCountDto;
import com.ranit.connectionHub.notification_service.entity.NotificationType;
import com.ranit.connectionHub.notification_service.exception.ResourceNotFoundException;
import com.ranit.connectionHub.notification_service.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
class NotificationControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NotificationService notificationService;

    @Test
    void listsMyNotifications() throws Exception {
        NotificationDto dto = new NotificationDto(9L, NotificationType.CONNECTION_REQUEST_RECEIVED, "Bob sent you a request", 2L, null, false, null);
        when(notificationService.getMyNotifications(1L, false, 0, 10)).thenReturn(new PageResponse<>(List.of(dto), 0, 10, 1, 1));

        mockMvc.perform(get("/core").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("CONNECTION_REQUEST_RECEIVED"))
                .andExpect(jsonPath("$.content[0].actorUserId").value(2))
                .andExpect(jsonPath("$.content[0].read").value(false))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void unreadCount() throws Exception {
        when(notificationService.getUnreadCount(1L)).thenReturn(new UnreadCountDto(4));

        mockMvc.perform(get("/core/unread-count").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(4));
    }

    @Test
    void markingAnotherUsersNotificationIs404() throws Exception {
        doThrow(new ResourceNotFoundException("Notification not found with ID: 5")).when(notificationService).markAsRead(1L, 5L);

        mockMvc.perform(patch("/core/5/read").header("X-User-Id", "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Notification not found with ID: 5"));
    }

    @Test
    void markingMyNotificationIs204() throws Exception {
        mockMvc.perform(patch("/core/5/read").header("X-User-Id", "1")).andExpect(status().isNoContent());
        verify(notificationService).markAsRead(1L, 5L);
    }

    @Test
    void markAllReturnsTheCount() throws Exception {
        when(notificationService.markAllAsRead(1L)).thenReturn(new MarkedAsReadDto(3));

        mockMvc.perform(patch("/core/read-all").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedAsRead").value(3));
    }

    @Test
    void pageSizeIsValidated() throws Exception {
        mockMvc.perform(get("/core").param("size", "500").header("X-User-Id", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("size must be between 1 and 50"));
        verifyNoInteractions(notificationService);
    }

    @Test
    void requestsWithoutAnIdentityAre401() throws Exception {
        mockMvc.perform(get("/core/unread-count")).andExpect(status().isUnauthorized());
        verifyNoInteractions(notificationService);
    }
}
