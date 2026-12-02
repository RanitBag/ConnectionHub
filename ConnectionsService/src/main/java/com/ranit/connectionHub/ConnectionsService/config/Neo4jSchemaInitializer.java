package com.ranit.connectionHub.ConnectionsService.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Component;

/**
 * Makes Person.userId unique in Neo4j. This also creates an index, so the "find a person by userId"
 * lookup every query starts with no longer scans all nodes. Idempotent ("IF NOT EXISTS").
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Neo4jSchemaInitializer implements ApplicationRunner {

    private final Neo4jClient neo4jClient;

    @Override
    public void run(ApplicationArguments args) {
        try {
            neo4jClient.query("CREATE CONSTRAINT person_user_id_unique IF NOT EXISTS "
                    + "FOR (p:Person) REQUIRE p.userId IS UNIQUE").run();
            log.info("Neo4j constraint person_user_id_unique is in place");
        } catch (Exception e) {
            // Don't stop the service (e.g. Neo4j briefly unavailable, or existing duplicates to clean up first)
            log.warn("Could not create the Person.userId unique constraint: {}", e.getMessage());
        }
    }
}
