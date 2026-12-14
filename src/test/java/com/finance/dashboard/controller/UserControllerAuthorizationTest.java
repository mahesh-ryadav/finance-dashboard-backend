package com.finance.dashboard.controller;

import com.finance.dashboard.dto.response.UserResponse;
import com.finance.dashboard.enums.Role;
import com.finance.dashboard.security.CustomUserDetailsService;
import com.finance.dashboard.security.JwtUserVerifier;
import com.finance.dashboard.security.JwtUtil;
import com.finance.dashboard.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@Import(com.finance.dashboard.security.SecurityConfig.class)
class UserControllerAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtUtil jwtUtil;

    @MockitoBean
    private JwtUserVerifier jwtUserVerifier;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private JpaMetamodelMappingContext jpaMappingContext;

    @Test
    void viewerCannotCreateAdministrator() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .with(user("viewer").roles("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New Admin","email":"admin@example.com","password":"secret123","role":"ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        verify(userService, never()).createUser(any());
    }

    @Test
    void analystCannotCreateAdministrator() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .with(user("analyst").roles("ANALYST"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New Admin","email":"admin@example.com","password":"secret123","role":"ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        verify(userService, never()).createUser(any());
    }

    @Test
    void viewerCannotPromoteAnAccountToAdministrator() throws Exception {
        mockMvc.perform(put("/api/v1/users/1")
                        .with(user("viewer").roles("VIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());

        verify(userService, never()).updateUser(any(Long.class), any());
    }

    @Test
    void analystCannotPromoteAnAccountToAdministrator() throws Exception {
        mockMvc.perform(put("/api/v1/users/1")
                        .with(user("analyst").roles("ANALYST"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());

        verify(userService, never()).updateUser(any(Long.class), any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void administratorCanCreateUserWithHigherRole() throws Exception {
        when(userService.createUser(any())).thenReturn(UserResponse.builder().role(Role.ADMIN).build());

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New Admin","email":"admin@example.com","password":"secret123","role":"ADMIN"}
                                """))
                .andExpect(status().isCreated());

        verify(userService).createUser(any());
    }
}
