package com.ranit.connectionHub.ConnectionsService.repository;

import com.ranit.connectionHub.ConnectionsService.entity.Person;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.data.neo4j.repository.query.Query;

import java.util.List;
import java.util.Optional;

/**
 * Writes use MERGE rather than CREATE, so repeating them (a redelivered Kafka event, a double click,
 * two concurrent requests) never creates duplicate nodes or relationships.
 */
public interface PersonRepository extends Neo4jRepository<Person, Long> {

    Optional<Person> findByUserId(Long userId);

    boolean existsByUserId(Long userId);

    /** Idempotent: creates the person once, later calls only refresh the name. */
    @Query("MERGE (p:Person {userId: $userId}) SET p.name = $name")
    void upsertPerson(Long userId, String name);

    @Query("MATCH (me:Person {userId: $userId})-[:CONNECTED_TO]-(other:Person) " +
            "RETURN DISTINCT other ORDER BY other.name")
    List<Person> getFirstDegreeConnections(Long userId);

    @Query("MATCH (p1:Person {userId: $senderId})-[r:REQUESTED_TO]->(p2:Person {userId: $receiverId}) " +
            "RETURN count(r) > 0")
    boolean connectionRequestExists(Long senderId, Long receiverId);

    @Query("MATCH (p1:Person {userId: $senderId})-[r:CONNECTED_TO]-(p2:Person {userId: $receiverId}) " +
            "RETURN count(r) > 0")
    boolean alreadyConnected(Long senderId, Long receiverId);

    @Query("MATCH (p1:Person {userId: $senderId}), (p2:Person {userId: $receiverId}) " +
            "MERGE (p1)-[:REQUESTED_TO]->(p2)")
    void addConnectionRequest(Long senderId, Long receiverId);

    /** Replaces the pending request (either direction) with a single connection. */
    @Query("MATCH (p1:Person {userId: $senderId}), (p2:Person {userId: $receiverId}) " +
            "OPTIONAL MATCH (p1)-[r:REQUESTED_TO]-(p2) " +
            "DELETE r " +
            "MERGE (p1)-[:CONNECTED_TO]-(p2)")
    void acceptConnectionRequest(Long senderId, Long receiverId);

    @Query("MATCH (p1:Person {userId: $senderId})-[r:REQUESTED_TO]->(p2:Person {userId: $receiverId}) DELETE r")
    void deleteConnectionRequest(Long senderId, Long receiverId);

    @Query("MATCH (p1:Person {userId: $userId})-[r:CONNECTED_TO]-(p2:Person {userId: $otherUserId}) DELETE r")
    void removeConnection(Long userId, Long otherUserId);

    /** People who sent a request to this user. */
    @Query("MATCH (sender:Person)-[:REQUESTED_TO]->(me:Person {userId: $userId}) RETURN sender ORDER BY sender.name")
    List<Person> getReceivedRequests(Long userId);

    /** People this user sent a request to. */
    @Query("MATCH (me:Person {userId: $userId})-[:REQUESTED_TO]->(receiver:Person) RETURN receiver ORDER BY receiver.name")
    List<Person> getSentRequests(Long userId);

    /** People connected to both users. */
    @Query("MATCH (me:Person {userId: $userId})-[:CONNECTED_TO]-(mutual:Person)-[:CONNECTED_TO]-(other:Person {userId: $otherUserId}) " +
            "WHERE mutual <> me AND mutual <> other " +
            "RETURN DISTINCT mutual ORDER BY mutual.name")
    List<Person> getMutualConnections(Long userId, Long otherUserId);
}
