package com.ranit.connectionHub.ConnectionsService.event;

import lombok.Data;

/**
 * Copy of the connections-service event. The package and class name must match the producer's,
 * because the JSON deserializer picks the class from the Kafka type header.
 */
@Data
public class ConnectionRequestAcceptedEvent {
    private Long senderId;
    private Long accepterId;
    private String accepterName;
}
