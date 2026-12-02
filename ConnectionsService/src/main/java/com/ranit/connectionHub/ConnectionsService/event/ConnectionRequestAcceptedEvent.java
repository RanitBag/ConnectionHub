package com.ranit.connectionHub.ConnectionsService.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A connection request was accepted; the notification service notifies the original sender. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConnectionRequestAcceptedEvent {
    /** Who sent the request (gets notified). */
    private Long senderId;
    /** Who accepted it. */
    private Long accepterId;
    private String accepterName;
}
