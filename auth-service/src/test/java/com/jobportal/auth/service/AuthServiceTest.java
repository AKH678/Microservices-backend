package com.jobportal.auth.service;

import com.jobportal.auth.dto.AuthResponse;
import com.jobportal.auth.dto.LoginRequest;
import com.jobportal.auth.dto.RegisterRequest;
import com.jobportal.auth.model.Role;
import com.jobportal.auth.model.User;
import com.jobportal.auth.repository.UserRepository;
import com.jobportal.auth.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtUtil jwtUtil;

    @InjectMocks
    private AuthService authService;

    @Test
    void rejectsAdminSelfRegistration() {
        RegisterRequest request = new RegisterRequest("Mallory", "mallory@example.com", "secret123", Role.ADMIN);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    void registersWithNormalisedEmailAndReturnsToken() {
        when(userRepository.existsByEmail("jane@acme.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(7L);
            return user;
        });
        when(jwtUtil.generateToken(any(User.class))).thenReturn("jwt-token");

        AuthResponse response = authService.register(
                new RegisterRequest(" Jane ", "  Jane@Acme.COM ", "secret123", Role.JOB_SEEKER));

        assertThat(response.userId()).isEqualTo(7L);
        assertThat(response.email()).isEqualTo("jane@acme.com");
        assertThat(response.fullName()).isEqualTo("Jane");
        assertThat(response.token()).isEqualTo("jwt-token");
    }

    @Test
    void rejectsDuplicateEmail() {
        when(userRepository.existsByEmail("jane@acme.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Jane", "jane@acme.com", "secret123", Role.EMPLOYER)))
                .isInstanceOf(IllegalStateException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginFailsOnWrongPassword() {
        User user = User.builder().id(1L).fullName("Jane").email("jane@acme.com")
                .password("hashed").role(Role.EMPLOYER).build();
        when(userRepository.findByEmail("jane@acme.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("Jane@acme.com", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(jwtUtil);
    }
}
