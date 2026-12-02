package com.ranit.connectionHub.ConnectionsService.controller;

import com.ranit.connectionHub.ConnectionsService.dto.ConnectionRequestResultDto;
import com.ranit.connectionHub.ConnectionsService.dto.ConnectionSuggestionDto;
import com.ranit.connectionHub.ConnectionsService.entity.Person;
import com.ranit.connectionHub.ConnectionsService.exception.ResourceNotFoundException;
import com.ranit.connectionHub.ConnectionsService.service.ConnectionsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ConnectionsController.class)
class ConnectionsControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ConnectionsService connectionsService;

    @Test
    void sendingARequestReturnsItsStatus() throws Exception {
        when(connectionsService.sendConnectionRequest(2L)).thenReturn(
                new ConnectionRequestResultDto(ConnectionRequestResultDto.Status.CONNECTED, "now connected"));

        mockMvc.perform(post("/core/request/2").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONNECTED"));
    }

    @Test
    void requestToAnUnknownUserIs404() throws Exception {
        when(connectionsService.sendConnectionRequest(99L)).thenThrow(new ResourceNotFoundException("User not found with ID: 99"));

        mockMvc.perform(post("/core/request/99").header("X-User-Id", "1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("User not found with ID: 99"));
    }

    @Test
    void receivedRequestsAreListed() throws Exception {
        when(connectionsService.getReceivedRequests()).thenReturn(List.of(Person.builder().userId(2L).name("Bob").build()));

        mockMvc.perform(get("/core/requests/received").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value(2))
                .andExpect(jsonPath("$[0].name").value("Bob"));
    }

    @Test
    void suggestionsIncludeMutualCounts() throws Exception {
        when(connectionsService.getSuggestions(10)).thenReturn(List.of(new ConnectionSuggestionDto(3L, "Carol", 2)));

        mockMvc.perform(get("/core/suggestions").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Carol"))
                .andExpect(jsonPath("$[0].mutualConnections").value(2));
    }

    @Test
    void suggestionsLimitIsValidated() throws Exception {
        mockMvc.perform(get("/core/suggestions").param("limit", "500").header("X-User-Id", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("limit must be between 1 and 50"));
        verifyNoInteractions(connectionsService);
    }

    @Test
    void nonNumericUserIdIs400Not500() throws Exception {
        mockMvc.perform(get("/core/abc/first-degree").header("X-User-Id", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid value for userId: abc"));
    }

    @Test
    void withdrawAndRemoveReturn204() throws Exception {
        mockMvc.perform(delete("/core/request/2").header("X-User-Id", "1")).andExpect(status().isNoContent());
        verify(connectionsService).withdrawConnectionRequest(2L);

        mockMvc.perform(delete("/core/2").header("X-User-Id", "1")).andExpect(status().isNoContent());
        verify(connectionsService).removeConnection(2L);
    }
}
