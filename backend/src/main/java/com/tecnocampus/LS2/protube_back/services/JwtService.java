package com.tecnocampus.LS2.protube_back.services;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Objects;
import java.util.Optional;

/**
 * Creates and validates the signed tokens (JWT) that keep a user logged in.
 * <ul>
 *     <li>The <b>access token</b> is sent with every request and lasts a short time (minutes).</li>
 *     <li>The <b>refresh token</b> lasts much longer (days) and is only accepted by {@code POST /api/auth/refresh},
 *     which gives a new pair of tokens. So the session stays open while the user keeps coming back.</li>
 * </ul>
 * Both store the id of the user as the subject, its username (claim "username") and its token version (claim "ver");
 * a "type" claim tells them apart, so one can never be used as the other. The subject is the id because it never
 * changes, while the username can be changed or taken by a new account after a deletion. This class only checks the
 * signature, the expiration, the type and that the claims are there: whether the id, username and version are still
 * those of one user is checked against the database by {@link SessionService} and {@link AuthService#refresh(String)}.
 */
@Service
public class JwtService {

    static final String TYPE_CLAIM = "type";
    static final String USERNAME_CLAIM = "username";
    static final String VERSION_CLAIM = "ver";
    static final String ACCESS = "access";
    static final String REFRESH = "refresh";
    static final long DEFAULT_REFRESH_DAYS = 30;

    private final SecretKey key;
    private final Duration expiration;
    private final Duration refreshExpiration;

    @Autowired
    public JwtService(@Value("${pro_tube.jwt.secret}") String secret,
                      @Value("${pro_tube.jwt.expiration-minutes}") long expirationMinutes,
                      @Value("${pro_tube.jwt.refresh-expiration-days:30}") long refreshExpirationDays) {
        // HMAC-SHA256 needs a key of at least 32 bytes, otherwise this throws on startup
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiration = Duration.ofMinutes(expirationMinutes);
        this.refreshExpiration = Duration.ofDays(refreshExpirationDays);
    }

    public JwtService(String secret, long expirationMinutes) {
        this(secret, expirationMinutes, DEFAULT_REFRESH_DAYS);
    }

    /**
     * @param userId       id of the user ({@code User#getId()}), so the token never opens another account
     * @param tokenVersion current token version of the user ({@code User#getTokenVersion()})
     */
    public String generateToken(Long userId, String username, long tokenVersion) {
        return build(userId, username, tokenVersion, ACCESS, expiration);
    }

    /**
     * @param userId       id of the user ({@code User#getId()}), so the token never opens another account
     * @param tokenVersion current token version of the user ({@code User#getTokenVersion()})
     */
    public String generateRefreshToken(Long userId, String username, long tokenVersion) {
        return build(userId, username, tokenVersion, REFRESH, refreshExpiration);
    }

    // userId is a Long like User#getId(), so an unsaved user (null id) fails here with a clear message instead of an
    // unboxing NullPointerException in the caller
    private String build(Long userId, String username, long tokenVersion, String type, Duration validity) {
        // Only saved users have an id: a session of an unsaved user could not be checked
        Objects.requireNonNull(userId, "userId");
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userId.toString())
                .claim(USERNAME_CLAIM, username)
                .claim(TYPE_CLAIM, type)
                .claim(VERSION_CLAIM, tokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(validity)))
                .signWith(key)
                .compact();
    }

    /**
     * @return the user and version stored in an access token, or empty if the token is invalid, tampered, expired or
     * a refresh token
     */
    public Optional<SessionToken> readAccessToken(String token) {
        return parse(token)
                .filter(claims -> ACCESS.equals(claims.get(TYPE_CLAIM)))
                .flatMap(JwtService::toSessionToken);
    }

    /**
     * @return the user and version stored in a refresh token, or empty if the token is invalid, tampered, expired or
     * an access token
     */
    public Optional<SessionToken> readRefreshToken(String token) {
        return parse(token)
                .filter(claims -> REFRESH.equals(claims.get(TYPE_CLAIM)))
                .flatMap(JwtService::toSessionToken);
    }

    // Tokens issued before HH-107 (the username as subject, no "username" claim) or with claims this class never
    // writes are rejected: their users log in again
    private static Optional<SessionToken> toSessionToken(Claims claims) {
        Object username = claims.get(USERNAME_CLAIM);
        Object version = claims.get(VERSION_CLAIM);
        Optional<Long> userId = parseId(claims.getSubject());
        if (userId.isEmpty() || !(username instanceof String name) || !isWholeNumber(version)) {
            return Optional.empty();
        }
        return Optional.of(new SessionToken(userId.get(), name, ((Number) version).longValue()));
    }

    private static Optional<Long> parseId(String subject) {
        try {
            return Optional.of(Long.parseLong(subject));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static boolean isWholeNumber(Object value) {
        return value instanceof Integer || value instanceof Long;
    }

    private Optional<Claims> parse(String token) {
        try {
            return Optional.of(Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload());
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
