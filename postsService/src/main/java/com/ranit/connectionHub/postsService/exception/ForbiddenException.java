package com.ranit.connectionHub.postsService.exception;

/** The user is logged in but not allowed to do this (e.g. delete someone else's post): HTTP 403. */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
