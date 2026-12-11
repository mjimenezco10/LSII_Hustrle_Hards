package com.tecnocampus.LS2.protube_back.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import com.tecnocampus.LS2.protube_back.controller.dto.ErrorResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.tecnocampus.LS2.protube_back.controller.dto.AuthResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.GoogleConfigResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.GoogleLoginRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.LoginRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.RefreshTokenRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.RegisterRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.UserResponse;
import com.tecnocampus.LS2.protube_back.services.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Authentication", description = "Register, log in (username or Google) and the current user")
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Register", description = "Creates an account and logs in.")
    @ApiResponse(responseCode = "201", description = "Session of the new user")
    @ApiResponse(responseCode = "400", description = "Invalid data")
    @ApiResponse(responseCode = "409", description = "The username or the email is taken")
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @Operation(summary = "Log in",
            description = "Logs in with the username or the email (both in the \"username\" field, the email in any case) "
                    + "and the password. Paste the returned token in \"Authorize\".")
    @ApiResponse(responseCode = "200", description = "Session (access and refresh tokens, and the user)")
    @ApiResponse(responseCode = "400", description = "Invalid data")
    @ApiResponse(responseCode = "401", description = "Wrong username, email or password",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /**
     * "Sign in with Google": exchanges the Google ID token for a ProTube token. Answers 401 if Google's token is
     * not valid.
     */
    @Operation(summary = "Log in with Google", description = "Exchanges a Google ID token for a ProTube session.")
    @ApiResponse(responseCode = "200", description = "Session")
    @ApiResponse(responseCode = "400", description = "Missing credential")
    @ApiResponse(responseCode = "401", description = "The Google token is not valid",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/google")
    public ResponseEntity<AuthResponse> loginWithGoogle(@Valid @RequestBody GoogleLoginRequest request) {
        return ResponseEntity.ok(authService.loginWithGoogle(request.credential()));
    }

    /**
     * Client id of "Sign in with Google", so the frontend gets it from the backend at runtime (empty: disabled).
     */
    @Operation(summary = "Google login configuration",
            description = "Client id of \"Sign in with Google\"; empty when it is disabled.")
    @ApiResponse(responseCode = "200", description = "Client id")
    @GetMapping("/google/config")
    public ResponseEntity<GoogleConfigResponse> googleConfig() {
        return ResponseEntity.ok(new GoogleConfigResponse(authService.getGoogleClientId()));
    }

    /**
     * Exchanges a refresh token for a new session (new access and refresh tokens). Answers 401 if it is not valid.
     */
    @Operation(summary = "Refresh the session",
            description = "Exchanges a refresh token for new access and refresh tokens.")
    @ApiResponse(responseCode = "200", description = "New session")
    @ApiResponse(responseCode = "400", description = "Missing refresh token")
    @ApiResponse(responseCode = "401", description = "The refresh token is not valid",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request.refreshToken()));
    }

    /**
     * US-02: logs out on the server. The tokens of the user (access and refresh, on every device) stop being accepted.
     */
    @Operation(summary = "Log out",
            description = "Revokes every access and refresh token of the user, on every device.")
    @ApiResponse(responseCode = "204", description = "Logged out")
    @ApiResponse(responseCode = "401", description = "Missing, expired or already revoked token")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(Authentication authentication) {
        authService.logout(authentication.getName());
        return ResponseEntity.noContent().build();
    }

    /**
     * Returns the logged-in user. Answers 401 if the token is missing or expired (see SecurityConfig).
     */
    @Operation(summary = "Current user", description = "The user of the token.")
    @ApiResponse(responseCode = "200", description = "Logged-in user")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(Authentication authentication) {
        return ResponseEntity.ok(authService.getCurrentUser(authentication.getName()));
    }
}
