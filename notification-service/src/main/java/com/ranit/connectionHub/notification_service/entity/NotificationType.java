package com.ranit.connectionHub.notification_service.entity;

public enum NotificationType {
    /** A connection published a post. */
    POST_CREATED,
    /** Someone liked your post. */
    POST_LIKED,
    /** Someone sent you a connection request. */
    CONNECTION_REQUEST_RECEIVED,
    /** Someone accepted your connection request. */
    CONNECTION_REQUEST_ACCEPTED
}
