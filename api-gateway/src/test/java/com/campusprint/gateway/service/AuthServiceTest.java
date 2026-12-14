package com.campusprint.gateway.service;

import com.campusprint.gateway.dto.LoginRequest;
import com.campusprint.gateway.dto.LoginResponse;
import com.campusprint.gateway.exception.InvalidCredentialsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthServiceTest {

    private static final String TEST_SECRET =
            "Y2FtcHVzcHJpbnQtZGV2LXNlY3JldC1rZXktMjAyNi1jaGFuZ2UtaW4tcHJvZHVjdGlvbg==";

    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(TEST_SECRET, 3600);
        authService = new AuthService(new BCryptPasswordEncoder(), jwtService);
    }

    @Test
    void authenticate_studentCredentials_returnsJwtWithRoleStudent() {
        LoginResponse response = authService.authenticate(new LoginRequest("student1", "pass"));

        assertThat(response.username()).isEqualTo("student1");
        assertThat(response.role()).isEqualTo("ROLE_STUDENT");
        assertThat(response.tokenType()).isEqualTo("Bearer");

        JwtService.JwtPrincipal principal = jwtService.parseToken(response.accessToken());
        assertThat(principal.username()).isEqualTo("student1");
        assertThat(principal.role()).isEqualTo("ROLE_STUDENT");
    }

    @Test
    void authenticate_shopkeeperCredentials_returnsJwtWithRoleShopkeeper() {
        LoginResponse response = authService.authenticate(new LoginRequest("shopkeeper1", "pass"));

        assertThat(response.username()).isEqualTo("shopkeeper1");
        assertThat(response.role()).isEqualTo("ROLE_SHOPKEEPER");
    }

    @Test
    void authenticate_invalidPassword_throwsInvalidCredentialsException() {
        assertThatThrownBy(() -> authService.authenticate(new LoginRequest("student1", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void authenticate_unknownUser_throwsInvalidCredentialsException() {
        assertThatThrownBy(() -> authService.authenticate(new LoginRequest("ghost", "pass")))
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
