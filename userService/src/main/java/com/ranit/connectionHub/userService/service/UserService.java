package com.ranit.connectionHub.userService.service;

import com.ranit.connectionHub.userService.dto.PageResponse;
import com.ranit.connectionHub.userService.dto.PublicUserDto;
import com.ranit.connectionHub.userService.dto.UserDto;
import com.ranit.connectionHub.userService.entity.User;
import com.ranit.connectionHub.userService.exception.ResourceNotFoundException;
import com.ranit.connectionHub.userService.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final ModelMapper modelMapper;

    /** Full profile, including email: only for the user themselves. */
    public UserDto getCurrentUser(Long userId) {
        return modelMapper.map(findUser(userId), UserDto.class);
    }

    /** Public profile of any user (no email). */
    public PublicUserDto getUserById(Long userId) {
        return modelMapper.map(findUser(userId), PublicUserDto.class);
    }

    public PageResponse<PublicUserDto> searchByName(String name, int page, int size) {
        log.info("Searching users by name '{}' (page {}, size {})", name, page, size);
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by("name").ascending().and(Sort.by("id")));
        return PageResponse.of(
                userRepository.findByNameContainingIgnoreCase(name.trim(), pageRequest),
                user -> modelMapper.map(user, PublicUserDto.class));
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));
    }
}
