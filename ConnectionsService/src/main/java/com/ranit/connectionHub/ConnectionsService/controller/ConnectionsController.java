package com.ranit.connectionHub.ConnectionsService.controller;

import com.ranit.connectionHub.ConnectionsService.dto.ConnectionRequestResultDto;
import com.ranit.connectionHub.ConnectionsService.dto.ConnectionSuggestionDto;
import com.ranit.connectionHub.ConnectionsService.entity.Person;
import com.ranit.connectionHub.ConnectionsService.service.ConnectionsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Connections", description = "Connection requests and the connection graph (Neo4j)")
@RestController
@RequestMapping("/core")
@RequiredArgsConstructor
@Slf4j
public class ConnectionsController {

    private final ConnectionsService connectionsService;

    @Operation(summary = "List first-degree connections of a user")
    @GetMapping("/{userId}/first-degree")
    public ResponseEntity<List<Person>> getFirstDegreeConnections(@PathVariable Long userId) {
        return ResponseEntity.ok(connectionsService.getFirstDegreeConnectionsOfUser(userId));
    }

    @Operation(summary = "People you may know",
            description = "Friends of your friends you are not connected to yet, ranked by how many connections you share. "
                    + "A 2-hop graph query in Neo4j.")
    @GetMapping("/suggestions")
    public ResponseEntity<List<ConnectionSuggestionDto>> getSuggestions(
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "limit must be between 1 and 50")
            @Max(value = 50, message = "limit must be between 1 and 50") int limit) {
        return ResponseEntity.ok(connectionsService.getSuggestions(limit));
    }

    @Operation(summary = "Mutual connections with a user", description = "People connected to both you and this user.")
    @GetMapping("/{userId}/mutual")
    public ResponseEntity<List<Person>> getMutualConnections(@PathVariable Long userId) {
        return ResponseEntity.ok(connectionsService.getMutualConnections(userId));
    }

    @Operation(summary = "Connection requests you received", description = "People waiting for you to accept or reject.")
    @GetMapping("/requests/received")
    public ResponseEntity<List<Person>> getReceivedRequests() {
        return ResponseEntity.ok(connectionsService.getReceivedRequests());
    }

    @Operation(summary = "Connection requests you sent", description = "Requests still waiting for an answer.")
    @GetMapping("/requests/sent")
    public ResponseEntity<List<Person>> getSentRequests() {
        return ResponseEntity.ok(connectionsService.getSentRequests());
    }

    @Operation(summary = "Send a connection request to a user",
            description = "Returns REQUEST_SENT, or CONNECTED if that user had already sent you a request. "
                    + "The receiver is notified through Kafka. 404 if the user does not exist.")
    @PostMapping("/request/{userId}")
    public ResponseEntity<ConnectionRequestResultDto> sendConnectionRequest(@PathVariable Long userId) {
        return ResponseEntity.ok(connectionsService.sendConnectionRequest(userId));
    }

    @Operation(summary = "Withdraw a connection request you sent")
    @DeleteMapping("/request/{userId}")
    public ResponseEntity<Void> withdrawConnectionRequest(@PathVariable Long userId) {
        connectionsService.withdrawConnectionRequest(userId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Accept a connection request from a user", description = "The sender is notified through Kafka.")
    @PostMapping("/accept/{userId}")
    public ResponseEntity<Void> acceptConnectionRequest(@PathVariable Long userId) {
        connectionsService.acceptConnectionRequest(userId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Reject a connection request from a user")
    @PostMapping("/reject/{userId}")
    public ResponseEntity<Void> rejectConnectionRequest(@PathVariable Long userId) {
        connectionsService.rejectConnectionRequest(userId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Remove a connection")
    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> removeConnection(@PathVariable Long userId) {
        connectionsService.removeConnection(userId);
        return ResponseEntity.noContent().build();
    }
}
