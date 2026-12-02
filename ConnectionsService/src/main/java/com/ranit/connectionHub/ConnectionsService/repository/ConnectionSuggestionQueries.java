package com.ranit.connectionHub.ConnectionsService.repository;

import com.ranit.connectionHub.ConnectionsService.dto.ConnectionSuggestionDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class ConnectionSuggestionQueries {

    /**
     * "People you may know": friends of my friends (2 hops away) that I am not connected to and have no
     * pending request with, ranked by how many connections we share. One graph traversal; in SQL this
     * would be a self-join of the connections table with itself plus anti-joins.
     */
    static final String SUGGESTIONS = """
            MATCH (me:Person {userId: $userId})-[:CONNECTED_TO]-(friend:Person)-[:CONNECTED_TO]-(suggestion:Person)
            WHERE suggestion <> me
              AND NOT (me)-[:CONNECTED_TO]-(suggestion)
              AND NOT (me)-[:REQUESTED_TO]-(suggestion)
            RETURN suggestion.userId AS userId, suggestion.name AS name, count(DISTINCT friend) AS mutualConnections
            ORDER BY mutualConnections DESC, name ASC
            LIMIT $limit
            """;

    private final Neo4jClient neo4jClient;

    public List<ConnectionSuggestionDto> findSuggestions(Long userId, int limit) {
        return List.copyOf(neo4jClient.query(SUGGESTIONS)
                .bindAll(Map.of("userId", userId, "limit", limit))
                .fetchAs(ConnectionSuggestionDto.class)
                .mappedBy((typeSystem, record) -> new ConnectionSuggestionDto(
                        record.get("userId").asLong(),
                        record.get("name").asString(null),
                        record.get("mutualConnections").asLong()))
                .all());
    }
}
