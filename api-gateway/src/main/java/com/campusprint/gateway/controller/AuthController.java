package com.campusprint.gateway.controller;

import com.campusprint.gateway.dto.LoginRequest;
import com.campusprint.gateway.dto.LoginResponse;
import com.campusprint.gateway.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Issues stateless JWT tokens for CampusPrint demo users")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(
            summary = "Authenticate demo user",
            description = "Validates credentials (e.g. student1/pass or shopkeeper1/pass) and returns a signed JWT"
    )
    public Mono<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return Mono.fromSupplier(() -> authService.authenticate(request));
    }
}
