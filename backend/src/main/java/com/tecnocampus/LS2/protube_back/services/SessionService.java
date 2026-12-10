package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Decides whether the access token of a request opens a session (used by the JWT filter of the security chain).
 * <p>
 * A signed, unexpired token is not enough: its version must still be the current token version of its user, which
 * is read from the database on every request. So a logout or a password change ({@code User#revokeTokens()}) rejects
 * the old tokens at once. Deleting or renaming the user rejects them too, but only while no new account takes that
 * username, because tokens identify the user by its username. Users are not cached; if a cache of users is added, it
 * must be evicted whenever the version changes.
 */
@Service
public class SessionService {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    public SessionService(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    /**
     * @return the username of the session, or empty if the token is invalid, expired, a refresh token, or revoked
     */
    @Transactional(readOnly = true)
    public Optional<String> authenticate(String accessToken) {
        return jwtService.readAccessToken(accessToken)
                .filter(this::isCurrent)
                .map(SessionToken::username);
    }

    private boolean isCurrent(SessionToken token) {
        return userRepository.findTokenVersionByUsername(token.username())
                .filter(version -> version == token.version())
                .isPresent();
    }
}
