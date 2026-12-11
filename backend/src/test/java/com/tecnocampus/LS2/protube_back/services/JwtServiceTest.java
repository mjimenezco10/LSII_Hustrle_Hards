package com.tecnocampus.LS2.protube_back.services;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET = "test-secret-with-at-least-32-characters!!";

    JwtService jwtService = new JwtService(SECRET, 60);

    @Test
    void shouldReadTheUserFromGeneratedToken() {
        String token = jwtService.generateToken(1L, "alice", 0);

        assertEquals(Optional.of(new SessionToken(1, "alice", 0)), jwtService.readAccessToken(token));
    }

    @Test
    void shouldStoreTheIdAsSubjectAndTheUsernameAsAClaim() {
        var claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(jwtService.generateToken(42L, "alice", 3))
                .getPayload();

        assertEquals("42", claims.getSubject());
        assertEquals("alice", claims.get("username"));
    }

    @Test
    void shouldNotIssueATokenForAUserWithoutId() {
        assertThrows(NullPointerException.class, () -> jwtService.generateToken(null, "alice", 0));
    }

    @Test
    void shouldRejectMalformedToken() {
        assertTrue(jwtService.readAccessToken("not-a-jwt").isEmpty());
    }

    @Test
    void shouldRejectEmptyToken() {
        assertTrue(jwtService.readAccessToken("").isEmpty());
    }

    @Test
    void shouldRejectExpiredToken() {
        JwtService alreadyExpired = new JwtService(SECRET, -1);
        String token = alreadyExpired.generateToken(1L, "alice", 0);

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }

    @Test
    void shouldRejectTokenSignedWithAnotherSecret() {
        JwtService otherService = new JwtService("another-secret-with-at-least-32-characters", 60);
        String token = otherService.generateToken(1L, "alice", 0);

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }

    @Test
    void shouldReadTheUserFromRefreshToken() {
        String refresh = jwtService.generateRefreshToken(1L, "alice", 0);

        assertEquals(Optional.of(new SessionToken(1, "alice", 0)), jwtService.readRefreshToken(refresh));
    }

    @Test
    void shouldNotAcceptRefreshTokenAsAccessToken() {
        String refresh = jwtService.generateRefreshToken(1L, "alice", 0);

        assertTrue(jwtService.readAccessToken(refresh).isEmpty());
    }

    @Test
    void shouldNotAcceptAccessTokenAsRefreshToken() {
        String access = jwtService.generateToken(1L, "alice", 0);

        assertTrue(jwtService.readRefreshToken(access).isEmpty());
    }

    @Test
    void shouldRejectExpiredRefreshToken() {
        JwtService alreadyExpired = new JwtService(SECRET, 60, -1);
        String refresh = alreadyExpired.generateRefreshToken(1L, "alice", 0);

        assertTrue(jwtService.readRefreshToken(refresh).isEmpty());
    }

    @Test
    void shouldKeepTheTokenVersionOfTheUser() {
        assertEquals(Optional.of(new SessionToken(1, "alice", 7)),
                jwtService.readAccessToken(jwtService.generateToken(1L, "alice", 7)));
        assertEquals(Optional.of(new SessionToken(1, "alice", 7)),
                jwtService.readRefreshToken(jwtService.generateRefreshToken(1L, "alice", 7)));
    }

    // A token signed with the right key but without the claims this class writes
    private static JwtBuilder signedToken() {
        return Jwts.builder()
                .expiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void tokenIssuedBeforeTheUserIdIsRejected() {
        // Tokens issued before HH-107 had the username as subject and no "username" claim
        String token = signedToken().subject("alice").claim("type", "access").claim("ver", 0).compact();

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }

    @Test
    void tokenWithoutUsernameIsRejected() {
        String token = signedToken().subject("1").claim("type", "access").claim("ver", 0).compact();

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }

    @Test
    void tokenWithoutTypeIsRejected() {
        String token = signedToken().subject("1").claim("username", "alice").claim("ver", 0).compact();

        assertTrue(jwtService.readAccessToken(token).isEmpty());
        assertTrue(jwtService.readRefreshToken(token).isEmpty());
    }

    @Test
    void tokenWithoutVersionIsRejected() {
        String token = signedToken().subject("1").claim("username", "alice").claim("type", "access").compact();

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }

    @Test
    void tokenWithANonNumericVersionIsRejected() {
        String token = signedToken().subject("1").claim("username", "alice").claim("type", "access")
                .claim("ver", "latest").compact();

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }

    @Test
    void tokenWithoutSubjectIsRejected() {
        String token = signedToken().claim("username", "alice").claim("type", "access").claim("ver", 0).compact();

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }
}
