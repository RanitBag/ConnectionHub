package com.ranit.connectionHub.ConnectionsService.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Someone sent a connection request; the notification service notifies the receiver. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConnectionRequestSentEvent {
    private Long senderId;
    private String senderName;
    private Long receiverId;
}
