package com.ranit.connectionHub.userService.service;

import com.ranit.connectionHub.userService.dto.PageResponse;
import com.ranit.connectionHub.userService.dto.PublicUserDto;
import com.ranit.connectionHub.userService.entity.User;
import com.ranit.connectionHub.userService.exception.ResourceNotFoundException;
import com.ranit.connectionHub.userService.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService userService = new UserService(userRepository, new ModelMapper());

    @Test
    void publicProfileDoesNotCarryTheEmail() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, "Ranit Bag")));

        PublicUserDto dto = userService.getUserById(1L);

        assertThat(dto.getId()).isEqualTo(1L);
        assertThat(dto.getName()).isEqualTo("Ranit Bag");
    }

    @Test
    void currentUserIncludesTheEmail() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, "Ranit Bag")));

        assertThat(userService.getCurrentUser(1L).getEmail()).isEqualTo("user1@example.com");
    }

    @Test
    void missingUserThrowsNotFound() {
        when(userRepository.findById(42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUserById(42L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found with ID: 42");
    }

    @Test
    void searchTrimsTheNameAndSortsByName() {
        when(userRepository.findByNameContainingIgnoreCase(eq("ran"), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(user(1L, "Ranit Bag")), inv.getArgument(1), 1));

        PageResponse<PublicUserDto> result = userService.searchByName("  ran ", 2, 5);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).findByNameContainingIgnoreCase(eq("ran"), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
        assertThat(pageable.getValue().getSort().getOrderFor("name").getDirection()).isEqualTo(Sort.Direction.ASC);
        assertThat(result.content()).extracting(PublicUserDto::getName).containsExactly("Ranit Bag");
        assertThat(result.page()).isEqualTo(2);
        assertThat(result.totalElements()).isEqualTo(11);   // 2 full pages of 5 before this one + 1
    }

    private static User user(Long id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setEmail("user" + id + "@example.com");
        user.setPassword("hashed");
        return user;
    }
}
