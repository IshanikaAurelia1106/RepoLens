package com.repolens.security;

import com.repolens.config.AppProperties;
import com.repolens.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties();
        props.setJwtSecret("unit-test-jwt-secret-key-over-32-bytes");
        jwtService = new JwtService(props);
    }

    @Test
    void sessionTokenRoundTripReturnsUserId() {
        User user = new User();
        user.setId(42L);
        user.setUsername("octocat");
        user.setRole("USER");

        String token = jwtService.createSessionToken(user);
        assertThat(jwtService.parseUserIdFromSessionToken(token)).contains(42L);
        assertThat(jwtService.parseUserIdFromSessionToken(token + "tampered")).isEmpty();
    }

    @Test
    void oauthStateValidationRequiresMatchingToken() {
        String state = jwtService.createOAuthStateToken();
        assertThat(jwtService.validateOAuthStateToken(state, state)).isTrue();
        assertThat(jwtService.validateOAuthStateToken(state, "other-state")).isFalse();
        assertThat(jwtService.validateOAuthStateToken(null, state)).isFalse();
    }
}
