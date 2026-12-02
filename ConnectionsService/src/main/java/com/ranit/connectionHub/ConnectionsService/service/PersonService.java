package com.ranit.connectionHub.ConnectionsService.service;

import com.ranit.connectionHub.ConnectionsService.repository.PersonRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class PersonService {

    private final PersonRepository personRepository;

    /**
     * Idempotent: Kafka delivers at-least-once, so the same user-created event can arrive twice.
     * MERGE (plus the unique constraint on userId) keeps exactly one Person per user.
     */
    public void createPerson(Long userId, String name) {
        personRepository.upsertPerson(userId, name);
        log.info("Person {} is in the connections graph", userId);
    }
}
