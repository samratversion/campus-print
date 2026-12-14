package com.campusprint.gateway.service;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET =
            "Y2FtcHVzcHJpbnQtZGV2LXNlY3JldC1rZXktMjAyNi1jaGFuZ2UtaW4tcHJvZHVjdGlvbg==";

    @Test
    void generateAndParseToken_roundTripsSubjectAndRole() {
        JwtService jwtService = new JwtService(TEST_SECRET, 3600);

        String token = jwtService.generateToken("student1", "ROLE_STUDENT");
        JwtService.JwtPrincipal principal = jwtService.parseToken(token);

        assertThat(principal.username()).isEqualTo("student1");
        assertThat(principal.role()).isEqualTo("ROLE_STUDENT");
    }

    @Test
    void parseToken_tamperedToken_throwsJwtException() {
        JwtService jwtService = new JwtService(TEST_SECRET, 3600);
        String token = jwtService.generateToken("student1", "ROLE_STUDENT");
        String tampered = token.substring(0, token.length() - 4) + "abcd";

        assertThatThrownBy(() -> jwtService.parseToken(tampered))
                .isInstanceOf(JwtException.class);
    }
}
