package com.ranit.connectionHub.ConnectionsService.dto;

/** A "people you may know" entry: a friend of a friend, with how many connections you share. */
public record ConnectionSuggestionDto(Long userId, String name, long mutualConnections) {
}
