package com.tomato.auth;

import com.tomato.auth.config.JwtProperties;
import com.tomato.auth.domain.AccountStatus;
import com.tomato.auth.domain.User;
import com.tomato.auth.domain.UserRole;
import com.tomato.auth.security.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String TEST_SECRET = "dG9tYXRvLWxpdmUtdGVzdC1zZWNyZXQta2V5LTIwMjYtMzItYnl0ZXM=";

    @Test
    void generatesAndValidatesAccessToken() {
        JwtProperties props = new JwtProperties(TEST_SECRET, 900, 604800, "tomato-live-test");
        JwtService jwtService = new JwtService(props, new MockEnvironment());
        User user = new User(
                UUID.randomUUID(),
                "Priya Sharma",
                "priya@example.com",
                "+919999999999",
                "hashed",
                UserRole.CUSTOMER,
                AccountStatus.ACTIVE,
                null
        );

        String token = jwtService.generateAccessToken(user);
        var parsed = jwtService.parseAndValidate(token);

        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(user.getId());
        assertThat(parsed.get().role()).isEqualTo(UserRole.CUSTOMER);
    }

    @Test
    void rejectsExpiredToken() {
        JwtProperties props = new JwtProperties(TEST_SECRET, 900, 604800, "tomato-live-test");
        JwtService jwtService = new JwtService(props, new MockEnvironment());

        String expiredToken = Jwts.builder()
                .issuer("tomato-live-test")
                .subject(UUID.randomUUID().toString())
                .claim("email", "expired@example.com")
                .claim("role", "CUSTOMER")
                .issuedAt(Date.from(Instant.now().minusSeconds(1800)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(TEST_SECRET)))
                .compact();

        assertThat(jwtService.parseAndValidate(expiredToken)).isEmpty();
    }

    @Test
    void rejectsTamperedToken() {
        JwtProperties props = new JwtProperties(TEST_SECRET, 900, 604800, "tomato-live-test");
        JwtService jwtService = new JwtService(props, new MockEnvironment());

        assertThat(jwtService.parseAndValidate("not.a.valid.jwt")).isEmpty();
    }
}
