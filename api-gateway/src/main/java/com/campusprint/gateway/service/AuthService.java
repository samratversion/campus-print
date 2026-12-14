package com.campusprint.gateway.service;

import com.campusprint.gateway.dto.LoginRequest;
import com.campusprint.gateway.dto.LoginResponse;
import com.campusprint.gateway.exception.InvalidCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class AuthService {

    private final Map<String, DemoUser> users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        String encodedDemoPass = passwordEncoder.encode("pass");
        this.users = Map.of(
                "student1", new DemoUser("student1", encodedDemoPass, "ROLE_STUDENT"),
                "student2", new DemoUser("student2", encodedDemoPass, "ROLE_STUDENT"),
                "shopkeeper1", new DemoUser("shopkeeper1", encodedDemoPass, "ROLE_SHOPKEEPER")
        );
    }

    public LoginResponse authenticate(LoginRequest request) {
        DemoUser user = users.get(request.username().trim());
        if (user == null || !passwordEncoder.matches(request.password(), user.passwordHash())) {
            throw new InvalidCredentialsException("Invalid username or password");
        }

        String token = jwtService.generateToken(user.username(), user.role());
        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                user.username(),
                user.role()
        );
    }

    private record DemoUser(String username, String passwordHash, String role) {
    }
}
