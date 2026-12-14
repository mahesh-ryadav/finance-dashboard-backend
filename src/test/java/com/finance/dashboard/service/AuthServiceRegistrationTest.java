package com.finance.dashboard.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finance.dashboard.dto.request.RegisterRequest;
import com.finance.dashboard.dto.response.AuthResponse;
import com.finance.dashboard.entity.User;
import com.finance.dashboard.enums.Role;
import com.finance.dashboard.repository.UserRepository;
import com.finance.dashboard.security.CustomUserDetailsService;
import com.finance.dashboard.security.JwtUtil;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceRegistrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private CustomUserDetailsService userDetailsService;

    @InjectMocks
    private AuthService authService;

    static Stream<String> registrationRequests() {
        return Stream.of(
                "{\"name\":\"Test User\",\"email\":\"test@example.com\",\"password\":\"secret123\"}",
                "{\"name\":\"Test User\",\"email\":\"test@example.com\",\"password\":\"secret123\",\"role\":\"ADMIN\"}",
                "{\"name\":\"Test User\",\"email\":\"test@example.com\",\"password\":\"secret123\",\"role\":\"ANALYST\"}",
                "{\"name\":\"Test User\",\"email\":\"test@example.com\",\"password\":\"secret123\",\"role\":\"VIEWER\"}"
        );
    }

    @ParameterizedTest
    @MethodSource("registrationRequests")
    void publicRegistrationAlwaysPersistsViewerRole(String json) throws Exception {
        RegisterRequest request = objectMapper.readValue(json, RegisterRequest.class);
        UserDetails userDetails = org.springframework.security.core.userdetails.User
                .withUsername("test@example.com")
                .password("encoded")
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_VIEWER")))
                .build();

        when(userRepository.existsByEmailAndIsDeletedFalse(anyString())).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(1L);
            return user;
        });
        when(userDetailsService.loadUserByUsername("test@example.com")).thenReturn(userDetails);
        when(jwtUtil.generateToken(any(UserDetails.class), eq(1L), eq("VIEWER"))).thenReturn("token");

        AuthResponse response = authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals(Role.VIEWER, userCaptor.getValue().getRole());
        assertEquals(Role.VIEWER, response.getRole());
        verify(jwtUtil).generateToken(any(UserDetails.class), eq(1L), eq("VIEWER"));
    }
}
