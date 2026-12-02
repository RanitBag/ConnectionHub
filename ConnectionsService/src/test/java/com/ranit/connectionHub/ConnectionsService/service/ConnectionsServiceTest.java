package com.ranit.connectionHub.ConnectionsService.service;

import com.ranit.connectionHub.ConnectionsService.auth.TestAuth;
import com.ranit.connectionHub.ConnectionsService.config.KafkaConfig;
import com.ranit.connectionHub.ConnectionsService.dto.ConnectionRequestResultDto;
import com.ranit.connectionHub.ConnectionsService.entity.Person;
import com.ranit.connectionHub.ConnectionsService.event.ConnectionRequestAcceptedEvent;
import com.ranit.connectionHub.ConnectionsService.event.ConnectionRequestSentEvent;
import com.ranit.connectionHub.ConnectionsService.exception.BadRequestException;
import com.ranit.connectionHub.ConnectionsService.exception.ResourceNotFoundException;
import com.ranit.connectionHub.ConnectionsService.repository.ConnectionSuggestionQueries;
import com.ranit.connectionHub.ConnectionsService.repository.PersonRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConnectionsServiceTest {

    private static final Long ME = 1L;
    private static final Long OTHER = 2L;

    private final PersonRepository repo = mock(PersonRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<Long, Object> kafka = mock(KafkaTemplate.class);
    private final ConnectionsService service = new ConnectionsService(repo, mock(ConnectionSuggestionQueries.class), kafka);

    @BeforeEach
    void setUp() {
        TestAuth.loginAs(ME);
        when(repo.findByUserId(ME)).thenReturn(Optional.of(person(ME, "Alice")));
        when(repo.findByUserId(OTHER)).thenReturn(Optional.of(person(OTHER, "Bob")));
    }

    @AfterEach
    void tearDown() {
        TestAuth.logout();
    }

    @Test
    void requestToAUserThatDoesNotExistIs404AndWritesNothing() {
        when(repo.findByUserId(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.sendConnectionRequest(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found with ID: 99");
        verify(repo, never()).addConnectionRequest(anyLong(), anyLong());
        verify(kafka, never()).send(any(), any(), any());
    }

    @Test
    void requestToMyselfIsRejected() {
        assertThatThrownBy(() -> service.sendConnectionRequest(ME)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void normalRequestIsStoredAndTheReceiverIsNotified() {
        ConnectionRequestResultDto result = service.sendConnectionRequest(OTHER);

        assertThat(result.status()).isEqualTo(ConnectionRequestResultDto.Status.REQUEST_SENT);
        verify(repo).addConnectionRequest(ME, OTHER);
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(kafka).send(eq(KafkaConfig.CONNECTION_REQUEST_SENT_TOPIC), eq(OTHER), event.capture());
        assertThat(event.getValue()).isEqualTo(new ConnectionRequestSentEvent(ME, "Alice", OTHER));
    }

    @Test
    void crossedRequestConnectsBothUsersInstead() {
        when(repo.connectionRequestExists(OTHER, ME)).thenReturn(true);

        ConnectionRequestResultDto result = service.sendConnectionRequest(OTHER);

        assertThat(result.status()).isEqualTo(ConnectionRequestResultDto.Status.CONNECTED);
        verify(repo).acceptConnectionRequest(OTHER, ME);
        verify(repo, never()).addConnectionRequest(anyLong(), anyLong());
        verify(kafka).send(KafkaConfig.CONNECTION_REQUEST_ACCEPTED_TOPIC, OTHER,
                new ConnectionRequestAcceptedEvent(OTHER, ME, "Alice"));
    }

    @Test
    void duplicateRequestIsRejected() {
        when(repo.connectionRequestExists(ME, OTHER)).thenReturn(true);

        assertThatThrownBy(() -> service.sendConnectionRequest(OTHER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Connection request already exists, cannot send again");
    }

    @Test
    void requestToAnExistingConnectionIsRejected() {
        when(repo.alreadyConnected(ME, OTHER)).thenReturn(true);

        assertThatThrownBy(() -> service.sendConnectionRequest(OTHER)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void acceptingNotifiesTheOriginalSender() {
        when(repo.connectionRequestExists(OTHER, ME)).thenReturn(true);

        service.acceptConnectionRequest(OTHER);

        verify(repo).acceptConnectionRequest(OTHER, ME);
        verify(kafka).send(KafkaConfig.CONNECTION_REQUEST_ACCEPTED_TOPIC, OTHER,
                new ConnectionRequestAcceptedEvent(OTHER, ME, "Alice"));
    }

    @Test
    void withdrawingWithoutAPendingRequestIsRejected() {
        assertThatThrownBy(() -> service.withdrawConnectionRequest(OTHER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("You have no pending connection request to this user");
    }

    @Test
    void withdrawingDeletesMyPendingRequest() {
        when(repo.connectionRequestExists(ME, OTHER)).thenReturn(true);

        service.withdrawConnectionRequest(OTHER);

        verify(repo).deleteConnectionRequest(ME, OTHER);
    }

    @Test
    void removingAConnectionRequiresBeingConnected() {
        assertThatThrownBy(() -> service.removeConnection(OTHER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("You are not connected to this user");

        when(repo.alreadyConnected(ME, OTHER)).thenReturn(true);
        service.removeConnection(OTHER);
        verify(repo).removeConnection(ME, OTHER);
    }

    @Test
    void mutualConnectionsWithAnUnknownUserIs404() {
        when(repo.findByUserId(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMutualConnections(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void creatingAPersonIsIdempotent() {
        PersonService personService = new PersonService(repo);

        personService.createPerson(5L, "Carol");
        personService.createPerson(5L, "Carol");

        // MERGE-based upsert every time; never a plain save/create
        verify(repo, org.mockito.Mockito.times(2)).upsertPerson(5L, "Carol");
        verify(repo, never()).save(any());
    }

    private static Person person(Long userId, String name) {
        return Person.builder().userId(userId).name(name).build();
    }
}
