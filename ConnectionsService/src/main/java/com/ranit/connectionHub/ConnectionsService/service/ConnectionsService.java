package com.ranit.connectionHub.ConnectionsService.service;

import com.ranit.connectionHub.ConnectionsService.auth.AuthContextHolder;
import com.ranit.connectionHub.ConnectionsService.config.KafkaConfig;
import com.ranit.connectionHub.ConnectionsService.dto.ConnectionRequestResultDto;
import com.ranit.connectionHub.ConnectionsService.dto.ConnectionSuggestionDto;
import com.ranit.connectionHub.ConnectionsService.entity.Person;
import com.ranit.connectionHub.ConnectionsService.event.ConnectionRequestAcceptedEvent;
import com.ranit.connectionHub.ConnectionsService.event.ConnectionRequestSentEvent;
import com.ranit.connectionHub.ConnectionsService.exception.BadRequestException;
import com.ranit.connectionHub.ConnectionsService.exception.ResourceNotFoundException;
import com.ranit.connectionHub.ConnectionsService.repository.ConnectionSuggestionQueries;
import com.ranit.connectionHub.ConnectionsService.repository.PersonRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

import static com.ranit.connectionHub.ConnectionsService.dto.ConnectionRequestResultDto.Status.CONNECTED;
import static com.ranit.connectionHub.ConnectionsService.dto.ConnectionRequestResultDto.Status.REQUEST_SENT;

@Service
@Slf4j
@RequiredArgsConstructor
public class ConnectionsService {

    private final PersonRepository personRepository;
    private final ConnectionSuggestionQueries suggestionQueries;
    private final KafkaTemplate<Long, Object> kafkaTemplate;

    public List<Person> getFirstDegreeConnectionsOfUser(Long userId) {
        log.info("Getting first degree connections of user with ID: {}", userId);
        return personRepository.getFirstDegreeConnections(userId);
    }

    /**
     * Sends a connection request. If the other user had already sent us one, both clearly want to
     * connect, so the request is accepted instead of leaving two crossed pending requests.
     */
    public ConnectionRequestResultDto sendConnectionRequest(Long receiverId) {
        Long senderId = AuthContextHolder.getCurrentUserId();
        log.info("sending connection request with senderId: {}, receiverId: {}", senderId, receiverId);
        if (senderId.equals(receiverId)) {
            throw new BadRequestException("Both sender and receiver are the same");
        }
        Person sender = findPerson(senderId);
        findPerson(receiverId);

        if (personRepository.alreadyConnected(senderId, receiverId)) {
            throw new BadRequestException("Already connected users, cannot add connection request");
        }
        if (personRepository.connectionRequestExists(senderId, receiverId)) {
            throw new BadRequestException("Connection request already exists, cannot send again");
        }
        if (personRepository.connectionRequestExists(receiverId, senderId)) {
            personRepository.acceptConnectionRequest(receiverId, senderId);
            publishAccepted(receiverId, sender);
            log.info("Crossed requests between {} and {}: connected them", senderId, receiverId);
            return new ConnectionRequestResultDto(CONNECTED,
                    "This user had already sent you a connection request, so you are now connected");
        }

        personRepository.addConnectionRequest(senderId, receiverId);
        kafkaTemplate.send(KafkaConfig.CONNECTION_REQUEST_SENT_TOPIC, receiverId, ConnectionRequestSentEvent.builder()
                .senderId(senderId)
                .senderName(sender.getName())
                .receiverId(receiverId)
                .build());
        log.info("Successfully sent the connection request");
        return new ConnectionRequestResultDto(REQUEST_SENT, "Connection request sent");
    }

    public void acceptConnectionRequest(Long senderId) {
        Long receiverId = AuthContextHolder.getCurrentUserId();
        log.info("Accepting a connection request with senderId: {}, receiverId: {}", senderId, receiverId);
        if (senderId.equals(receiverId)) {
            throw new BadRequestException("Both sender and receiver are the same");
        }
        Person receiver = findPerson(receiverId);
        findPerson(senderId);
        if (personRepository.alreadyConnected(senderId, receiverId)) {
            throw new BadRequestException("Already connected users, cannot accept connection request again");
        }
        if (!personRepository.connectionRequestExists(senderId, receiverId)) {
            throw new BadRequestException("No Connection request exists, cannot accept without request");
        }
        personRepository.acceptConnectionRequest(senderId, receiverId);
        publishAccepted(senderId, receiver);
        log.info("Successfully accepted the connection request with senderId: {}, receiverId: {}", senderId, receiverId);
    }

    public void rejectConnectionRequest(Long senderId) {
        Long receiverId = AuthContextHolder.getCurrentUserId();
        log.info("Rejecting a connection request with senderId: {}, receiverId: {}", senderId, receiverId);
        if (senderId.equals(receiverId)) {
            throw new BadRequestException("Both sender and receiver are the same");
        }
        if (!personRepository.connectionRequestExists(senderId, receiverId)) {
            throw new BadRequestException("No Connection request exists, cannot reject it");
        }
        personRepository.deleteConnectionRequest(senderId, receiverId);
        log.info("Successfully rejected the connection request with senderId: {}, receiverId: {}", senderId, receiverId);
    }

    /** The sender takes back a request that has not been answered yet. */
    public void withdrawConnectionRequest(Long receiverId) {
        Long senderId = AuthContextHolder.getCurrentUserId();
        if (!personRepository.connectionRequestExists(senderId, receiverId)) {
            throw new BadRequestException("You have no pending connection request to this user");
        }
        personRepository.deleteConnectionRequest(senderId, receiverId);
        log.info("User {} withdrew the connection request to {}", senderId, receiverId);
    }

    public void removeConnection(Long otherUserId) {
        Long userId = AuthContextHolder.getCurrentUserId();
        if (!personRepository.alreadyConnected(userId, otherUserId)) {
            throw new BadRequestException("You are not connected to this user");
        }
        personRepository.removeConnection(userId, otherUserId);
        log.info("User {} removed the connection with {}", userId, otherUserId);
    }

    public List<Person> getReceivedRequests() {
        return personRepository.getReceivedRequests(AuthContextHolder.getCurrentUserId());
    }

    public List<Person> getSentRequests() {
        return personRepository.getSentRequests(AuthContextHolder.getCurrentUserId());
    }

    public List<Person> getMutualConnections(Long otherUserId) {
        Long userId = AuthContextHolder.getCurrentUserId();
        findPerson(otherUserId);
        return personRepository.getMutualConnections(userId, otherUserId);
    }

    public List<ConnectionSuggestionDto> getSuggestions(int limit) {
        return suggestionQueries.findSuggestions(AuthContextHolder.getCurrentUserId(), limit);
    }

    private Person findPerson(Long userId) {
        return personRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));
    }

    private void publishAccepted(Long originalSenderId, Person accepter) {
        kafkaTemplate.send(KafkaConfig.CONNECTION_REQUEST_ACCEPTED_TOPIC, originalSenderId, ConnectionRequestAcceptedEvent.builder()
                .senderId(originalSenderId)
                .accepterId(accepter.getUserId())
                .accepterName(accepter.getName())
                .build());
    }
}
