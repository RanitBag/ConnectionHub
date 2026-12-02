package com.ranit.connectionHub.ConnectionsService.dto;

/** Result of sending a connection request. */
public record ConnectionRequestResultDto(Status status, String message) {

    public enum Status {
        /** The request was sent and is waiting for the other user. */
        REQUEST_SENT,
        /** The other user had already sent you a request, so you are now connected. */
        CONNECTED
    }
}
