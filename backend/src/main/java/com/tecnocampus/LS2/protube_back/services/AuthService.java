package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.controller.dto.AuthResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.LoginRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.RegisterRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.UserResponse;
import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final GoogleTokenVerifier googleTokenVerifier;
    private final SessionService sessionService;

    // Same rules as RegisterRequest
    private static final int USERNAME_MIN = 3;
    private static final int USERNAME_MAX = 30;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService,
                       GoogleTokenVerifier googleTokenVerifier, SessionService sessionService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.googleTokenVerifier = googleTokenVerifier;
        this.sessionService = sessionService;
    }

    /**
     * US-01: creates the account and logs the new user in straight away (returns a token).
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByUsername(username)) {
            throw new UserAlreadyExistsException("username", "error.username.taken", "Username is already taken");
        }
        // US-01: one account per email, whether it was created with this form or with Google
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new UserAlreadyExistsException("email", "error.email.taken", "Email is already registered");
        }

        User user = userRepository.save(new User(username, email, passwordEncoder.encode(request.password())));
        return session(user);
    }

    /**
     * US-02: checks the credentials and returns a token for the session. The {@code username} of the request is the
     * username or the email of the account.
     *
     * @throws InvalidCredentialsException if there is no such account or the password is wrong, always with the same
     *                                     message
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = findByUsernameOrEmail(request.username().trim())
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);

        return session(user);
    }

    // Usernames cannot contain '@' (RegisterRequest) and every email does, so a text never matches two accounts
    private Optional<User> findByUsernameOrEmail(String usernameOrEmail) {
        return usernameOrEmail.contains("@")
                ? userRepository.findByEmailIgnoreCase(usernameOrEmail)
                : userRepository.findByUsername(usernameOrEmail);
    }

    /**
     * "Sign in with Google". Never creates a second account for an email that is already registered (US-01):
     * <ol>
     *     <li>the account already linked to this Google account logs in, even if its email was changed later;</li>
     *     <li>otherwise the account with the same (verified by Google) email is linked to it and logs in;</li>
     *     <li>otherwise a new account is created. It gets a random password, so until the user sets one in the
     *     settings it can only log in with Google.</li>
     * </ol>
     */
    @Transactional
    public AuthResponse loginWithGoogle(String credential) {
        GoogleAccount account = googleTokenVerifier.verify(credential);

        User user = userRepository.findByGoogleId(account.subject())
                .or(() -> userRepository.findByEmailIgnoreCase(account.email()).map(existing -> link(existing, account)))
                .orElseGet(() -> userRepository.save(User.fromGoogle(
                        uniqueUsernameFor(account.email()),
                        account.email(),
                        passwordEncoder.encode(UUID.randomUUID().toString()),
                        account.subject())));

        return session(user);
    }

    /**
     * Renews a session: a valid refresh token gives a new access token and a new refresh token (the refresh token
     * rotates, so the session lasts while the user comes back before it expires).
     *
     * @throws InvalidRefreshTokenException if the token is invalid or expired, its user no longer exists or was
     *                                      renamed (the id is checked, so a new account with the same username does
     *                                      not match), or it was revoked by a logout or a password change (older
     *                                      token version)
     */
    @Transactional(readOnly = true)
    public AuthResponse refresh(String refreshToken) {
        User user = jwtService.readRefreshToken(refreshToken)
                .flatMap(token -> userRepository.findById(token.userId())
                        .filter(u -> u.getUsername().equals(token.username()))
                        .filter(u -> u.getTokenVersion() == token.version()))
                .orElseThrow(InvalidRefreshTokenException::new);
        return session(user);
    }

    /**
     * US-02: logs the user out on the server. Every access and refresh token issued to the user until now stops being
     * accepted, on every device.
     *
     * @throws InvalidCredentialsException if the user of the token no longer exists
     */
    @Transactional
    public void logout(String username) {
        User user = userRepository.findByUsername(username).orElseThrow(InvalidCredentialsException::new);
        sessionService.revokeTokens(user.getId());
    }

    private AuthResponse session(User user) {
        return new AuthResponse(jwtService.generateToken(user.getId(), user.getUsername(), user.getTokenVersion()),
                jwtService.generateRefreshToken(user.getId(), user.getUsername(), user.getTokenVersion()),
                UserResponse.from(user));
    }

    private User link(User user, GoogleAccount account) {
        if (user.getGoogleId() != null) {
            // The email now belongs to another Google account than the one linked before
            throw new UserAlreadyExistsException("email", "error.email.otherGoogleAccount",
                    "Email is already registered with another Google account");
        }
        user.linkGoogleAccount(account.subject());
        return user;
    }

    /**
     * Builds a valid, free username from the part of the email before the '@' (e.g. "john.doe" -> "john.doe",
     * then "john.doe1", "john.doe2"... if it is taken).
     */
    private String uniqueUsernameFor(String email) {
        String base = email.substring(0, email.indexOf('@')).replaceAll("[^A-Za-z0-9_.-]", "");
        if (base.length() < USERNAME_MIN) {
            base = "user" + base;
        }
        // Leave room for a numeric suffix
        base = base.substring(0, Math.min(base.length(), USERNAME_MAX - 4));

        String candidate = base;
        for (int suffix = 1; userRepository.existsByUsername(candidate); suffix++) {
            candidate = base + suffix;
        }
        return candidate;
    }

    public String getGoogleClientId() {
        return googleTokenVerifier.getClientId();
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(String username) {
        return userRepository.findByUsername(username)
                .map(UserResponse::from)
                .orElseThrow(InvalidCredentialsException::new);
    }
}
