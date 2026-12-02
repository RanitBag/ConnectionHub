package com.ranit.connectionHub.ConnectionsService.auth;

/** Lets tests outside the auth package set the "logged-in" user. */
public final class TestAuth {
    private TestAuth() {
    }

    public static void loginAs(Long userId) {
        AuthContextHolder.setCurrentUserId(userId);
    }

    public static void logout() {
        AuthContextHolder.clear();
    }
}
