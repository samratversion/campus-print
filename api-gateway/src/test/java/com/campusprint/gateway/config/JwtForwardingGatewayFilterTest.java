package com.campusprint.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class JwtForwardingGatewayFilterTest {

    private final JwtForwardingGatewayFilter filter = new JwtForwardingGatewayFilter();

    @Test
    void filter_authenticatedRequest_replacesSpoofedHeadersWithVerifiedIdentity() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/jobs/my")
                .header(JwtForwardingGatewayFilter.HEADER_USER_ID, "spoofed-user")
                .header(JwtForwardingGatewayFilter.HEADER_USER_ROLE, "ROLE_SHOPKEEPER")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> forwardedExchange = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwardedExchange.set(ex);
            return Mono.empty();
        };

        var auth = new UsernamePasswordAuthenticationToken(
                "student1", null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))
        );

        Mono<Void> result = filter.filter(exchange, chain)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth));

        StepVerifier.create(result).verifyComplete();

        assertThat(forwardedExchange.get().getRequest().getHeaders().getFirst(JwtForwardingGatewayFilter.HEADER_USER_ID))
                .isEqualTo("student1");
        assertThat(forwardedExchange.get().getRequest().getHeaders().getFirst(JwtForwardingGatewayFilter.HEADER_USER_ROLE))
                .isEqualTo("ROLE_STUDENT");
    }

    @Test
    void filter_anonymousRequest_stripsSpoofedIdentityHeaders() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/queue/wait-time")
                .header(JwtForwardingGatewayFilter.HEADER_USER_ID, "spoofed-user")
                .header(JwtForwardingGatewayFilter.HEADER_USER_ROLE, "ROLE_SHOPKEEPER")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> forwardedExchange = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwardedExchange.set(ex);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(forwardedExchange.get().getRequest().getHeaders().getFirst(JwtForwardingGatewayFilter.HEADER_USER_ID))
                .isNull();
        assertThat(forwardedExchange.get().getRequest().getHeaders().getFirst(JwtForwardingGatewayFilter.HEADER_USER_ROLE))
                .isNull();
    }
}
