package com.ranit.connectionHub.userService.controller;

import com.ranit.connectionHub.userService.dto.PageResponse;
import com.ranit.connectionHub.userService.dto.PublicUserDto;
import com.ranit.connectionHub.userService.dto.UserDto;
import com.ranit.connectionHub.userService.exception.ResourceNotFoundException;
import com.ranit.connectionHub.userService.service.AuthService;
import com.ranit.connectionHub.userService.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {UserController.class, UserProfileController.class})
class UserControllersWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthService authService;

    @MockBean
    private UserService userService;

    // ---------------------------------------------------------------- signup / login validation

    @Test
    void signupWithInvalidFieldsReturns400WithEveryProblem() throws Exception {
        mockMvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"email\":\"not-an-email\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("email: Email must be a valid email address")))
                .andExpect(jsonPath("$.error", containsString("name: Name is required")))
                .andExpect(jsonPath("$.error", containsString("password: Password must be between 8 and 72 characters")));
        verifyNoInteractions(authService);
    }

    @Test
    void signupWithValidFieldsReturns201() throws Exception {
        UserDto created = new UserDto();
        created.setId(1L);
        created.setName("Ranit Bag");
        created.setEmail("ranit@example.com");
        when(authService.signUp(any())).thenReturn(created);

        mockMvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ranit Bag\",\"email\":\"ranit@example.com\",\"password\":\"pass1234\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void loginWithBlankFieldsReturns400() throws Exception {
        mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("email: Email is required")))
                .andExpect(jsonPath("$.error", containsString("password: Password is required")));
        verifyNoInteractions(authService);
    }

    // ---------------------------------------------------------------- profile endpoints

    @Test
    void meReturnsTheCallersFullProfile() throws Exception {
        UserDto me = new UserDto();
        me.setId(7L);
        me.setName("Ranit Bag");
        me.setEmail("ranit@example.com");
        when(userService.getCurrentUser(7L)).thenReturn(me);

        mockMvc.perform(get("/core/me").header("X-User-Id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.email").value("ranit@example.com"));
    }

    @Test
    void publicProfileHasNoEmail() throws Exception {
        when(userService.getUserById(5L)).thenReturn(publicUser(5L, "Bob"));

        mockMvc.perform(get("/core/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bob"))
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    void unknownUserReturns404() throws Exception {
        when(userService.getUserById(99L)).thenThrow(new ResourceNotFoundException("User not found with ID: 99"));

        mockMvc.perform(get("/core/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("User not found with ID: 99"));
    }

    @Test
    void nonNumericUserIdReturns400() throws Exception {
        mockMvc.perform(get("/core/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid value for userId: abc"));
    }

    @Test
    void searchReturnsAPage() throws Exception {
        when(userService.searchByName("ra", 0, 10))
                .thenReturn(new PageResponse<>(List.of(publicUser(1L, "Ranit Bag")), 0, 10, 1, 1));

        mockMvc.perform(get("/core/search").param("name", "ra"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Ranit Bag"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void searchRejectsAnOutOfRangePageSize() throws Exception {
        mockMvc.perform(get("/core/search").param("name", "ra").param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("size must be between 1 and 50"));
        verifyNoInteractions(userService);
    }

    private static PublicUserDto publicUser(Long id, String name) {
        PublicUserDto dto = new PublicUserDto();
        dto.setId(id);
        dto.setName(name);
        return dto;
    }
}
