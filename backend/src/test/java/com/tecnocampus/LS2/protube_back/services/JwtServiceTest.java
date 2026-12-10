package com.tecnocampus.LS2.protube_back.services;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET = "test-secret-with-at-least-32-characters!!";

    JwtService jwtService = new JwtService(SECRET, 60);

    @Test
    void shouldReadUsernameFromGeneratedToken() {
        String token = jwtService.generateToken("alice", 0);

        assertEquals(Optional.of(new SessionToken("alice", 0)), jwtService.readAccessToken(token));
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
        String token = alreadyExpired.generateToken("alice", 0);

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }

    @Test
    void shouldRejectTokenSignedWithAnotherSecret() {
        JwtService otherService = new JwtService("another-secret-with-at-least-32-characters", 60);
        String token = otherService.generateToken("alice", 0);

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }

    @Test
    void shouldReadUsernameFromRefreshToken() {
        String refresh = jwtService.generateRefreshToken("alice", 0);

        assertEquals(Optional.of(new SessionToken("alice", 0)), jwtService.readRefreshToken(refresh));
    }

    @Test
    void shouldNotAcceptRefreshTokenAsAccessToken() {
        String refresh = jwtService.generateRefreshToken("alice", 0);

        assertTrue(jwtService.readAccessToken(refresh).isEmpty());
    }

    @Test
    void shouldNotAcceptAccessTokenAsRefreshToken() {
        String access = jwtService.generateToken("alice", 0);

        assertTrue(jwtService.readRefreshToken(access).isEmpty());
    }

    @Test
    void shouldRejectExpiredRefreshToken() {
        JwtService alreadyExpired = new JwtService(SECRET, 60, -1);
        String refresh = alreadyExpired.generateRefreshToken("alice", 0);

        assertTrue(jwtService.readRefreshToken(refresh).isEmpty());
    }

    @Test
    void shouldKeepTheTokenVersionOfTheUser() {
        assertEquals(Optional.of(new SessionToken("alice", 7)),
                jwtService.readAccessToken(jwtService.generateToken("alice", 7)));
        assertEquals(Optional.of(new SessionToken("alice", 7)),
                jwtService.readRefreshToken(jwtService.generateRefreshToken("alice", 7)));
    }

    @Test
    void tokenWithoutVersionClaimBelongsToVersionZero() {
        // Tokens issued before the version claim existed
        String token = Jwts.builder()
                .subject("alice")
                .expiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertEquals(Optional.of(new SessionToken("alice", 0)), jwtService.readAccessToken(token));
    }

    @Test
    void tokenWithANonNumericVersionIsRejected() {
        String token = Jwts.builder()
                .subject("alice")
                .claim("ver", "latest")
                .expiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertTrue(jwtService.readAccessToken(token).isEmpty());
    }
}
