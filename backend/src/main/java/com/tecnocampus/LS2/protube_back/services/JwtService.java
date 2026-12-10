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
import java.util.Optional;

/**
 * Creates and validates the signed tokens (JWT) that keep a user logged in.
 * <ul>
 *     <li>The <b>access token</b> is sent with every request and lasts a short time (minutes).</li>
 *     <li>The <b>refresh token</b> lasts much longer (days) and is only accepted by {@code POST /api/auth/refresh},
 *     which gives a new pair of tokens. So the session stays open while the user keeps coming back.</li>
 * </ul>
 * Both store the username and the token version of the user (claim "ver"); a "type" claim tells them apart, so one
 * can never be used as the other. This class only checks the signature, the expiration and the type: whether the
 * version is still the current one of the user is checked against the database by {@link SessionService} and
 * {@link AuthService#refresh(String)}.
 */
@Service
public class JwtService {

    static final String TYPE_CLAIM = "type";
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
     * @param tokenVersion current token version of the user ({@code User#getTokenVersion()})
     */
    public String generateToken(String username, long tokenVersion) {
        return build(username, tokenVersion, ACCESS, expiration);
    }

    /**
     * @param tokenVersion current token version of the user ({@code User#getTokenVersion()})
     */
    public String generateRefreshToken(String username, long tokenVersion) {
        return build(username, tokenVersion, REFRESH, refreshExpiration);
    }

    private String build(String username, long tokenVersion, String type, Duration validity) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(username)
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
        // Tokens issued before the "type" claim existed are access tokens
        return parse(token)
                .filter(claims -> !REFRESH.equals(claims.get(TYPE_CLAIM, String.class)))
                .flatMap(JwtService::toSessionToken);
    }

    /**
     * @return the user and version stored in a refresh token, or empty if the token is invalid, tampered, expired or
     * an access token
     */
    public Optional<SessionToken> readRefreshToken(String token) {
        return parse(token)
                .filter(claims -> REFRESH.equals(claims.get(TYPE_CLAIM, String.class)))
                .flatMap(JwtService::toSessionToken);
    }

    private static Optional<SessionToken> toSessionToken(Claims claims) {
        Object version = claims.get(VERSION_CLAIM);
        // Tokens issued before the "ver" claim existed belong to version 0, the version every user starts with
        if (version == null) {
            return Optional.of(new SessionToken(claims.getSubject(), 0));
        }
        // Any other value than a whole number is not a token issued by this class
        if (version instanceof Integer || version instanceof Long) {
            return Optional.of(new SessionToken(claims.getSubject(), ((Number) version).longValue()));
        }
        return Optional.empty();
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
