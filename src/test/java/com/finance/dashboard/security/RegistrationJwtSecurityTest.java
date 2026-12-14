package com.finance.dashboard.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finance.dashboard.dto.request.RegisterRequest;
import com.finance.dashboard.dto.response.AuthResponse;
import com.finance.dashboard.entity.User;
import com.finance.dashboard.enums.Role;
import com.finance.dashboard.repository.UserRepository;
import com.finance.dashboard.service.AuthService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationJwtSecurityTest {

    private static final String TEST_ONLY_JWT_SECRET =
            "test-only-signing-key-for-jwt-unit-tests-0123456789abcdef";
    private static final String EMAIL = "test@example.com";

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private CustomUserDetailsService userDetailsService;

    @Mock
    private JwtUserVerifier jwtUserVerifier;

    private JwtUtil jwtUtil;
    private AuthService authService;
    private JwtAuthFilter jwtAuthFilter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        jwtUtil = createJwtUtil(60_000);
        authService = new AuthService(
                userRepository,
                passwordEncoder,
                jwtUtil,
                authenticationManager,
                userDetailsService
        );
        jwtAuthFilter = new JwtAuthFilter(jwtUtil, jwtUserVerifier);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registrationTokenIsSignedViewerTokenAndAuthenticatesAsViewer() throws Exception {
        RegisterRequest request = new ObjectMapper().readValue("""
                {"name":"Test User","email":"test@example.com","password":"secret123","role":"ADMIN"}
                """, RegisterRequest.class);
        UserDetails userDetails = org.springframework.security.core.userdetails.User
                .withUsername(EMAIL)
                .password("encoded")
                .authorities("ROLE_VIEWER")
                .build();

        when(userRepository.existsByEmailAndIsDeletedFalse(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(42L);
            return user;
        });
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(userDetails);
        when(jwtUserVerifier.isUserAllowed(EMAIL, "VIEWER")).thenReturn(true);

        AuthResponse response = authService.register(request);

        assertEquals(Role.VIEWER, response.getRole());
        JwtUtil.ParsedToken parsedToken = jwtUtil.parseAndValidate(response.getToken()).orElseThrow();
        assertEquals(EMAIL, parsedToken.email());
        assertEquals(42L, parsedToken.userId());
        assertEquals("VIEWER", parsedToken.role());

        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        httpRequest.addHeader(SecurityConstants.HEADER_STRING,
                SecurityConstants.TOKEN_PREFIX + response.getToken());
        MockHttpServletResponse httpResponse = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        jwtAuthFilter.doFilter(httpRequest, httpResponse, filterChain);

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.isAuthenticated());
        Set<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        assertEquals(Set.of("ROLE_VIEWER"), authorities);
        assertFalse(authorities.contains("ROLE_ADMIN"));
        assertFalse(authorities.contains("ROLE_ANALYST"));
        verify(jwtUserVerifier).isUserAllowed(EMAIL, "VIEWER");
        verify(filterChain).doFilter(httpRequest, httpResponse);
    }

    @Test
    void expiredTokenIsRejectedAndDoesNotAuthenticate() throws Exception {
        JwtUtil expiredJwtUtil = createJwtUtil(-1_000);
        JwtAuthFilter expiredJwtAuthFilter = new JwtAuthFilter(expiredJwtUtil, jwtUserVerifier);
        UserDetails userDetails = org.springframework.security.core.userdetails.User
                .withUsername(EMAIL)
                .password("encoded")
                .authorities("ROLE_VIEWER")
                .build();
        String expiredToken = expiredJwtUtil.generateToken(userDetails, 42L, "VIEWER");

        assertTrue(expiredJwtUtil.parseAndValidate(expiredToken).isEmpty());

        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        httpRequest.addHeader(SecurityConstants.HEADER_STRING,
                SecurityConstants.TOKEN_PREFIX + expiredToken);
        MockHttpServletResponse httpResponse = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        expiredJwtAuthFilter.doFilter(httpRequest, httpResponse, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(jwtUserVerifier, never()).isUserAllowed(anyString(), anyString());
        verify(filterChain).doFilter(httpRequest, httpResponse);
    }

    private JwtUtil createJwtUtil(long expirationMillis) {
        JwtUtil utility = new JwtUtil();
        ReflectionTestUtils.setField(utility, "jwtSecret", TEST_ONLY_JWT_SECRET);
        ReflectionTestUtils.setField(utility, "jwtExpiration", expirationMillis);
        return utility;
    }
}
