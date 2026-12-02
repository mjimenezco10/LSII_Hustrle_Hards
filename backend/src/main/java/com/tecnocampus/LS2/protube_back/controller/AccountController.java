package com.tecnocampus.LS2.protube_back.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.tecnocampus.LS2.protube_back.controller.dto.AuthResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.ChangeEmailRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.ChangePasswordRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.ChangeUsernameRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.DeleteAccountRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.ProfileResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.UpdateProfileRequest;
import com.tecnocampus.LS2.protube_back.services.AccountDeletionService;
import com.tecnocampus.LS2.protube_back.services.AccountService;
import com.tecnocampus.LS2.protube_back.services.ProfileService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Account settings of the logged-in user (401 without a token, see SecurityConfig). Each change answers with a new
 * session (token and user) that the frontend keeps instead of the old one.
 */
@RestController
@Tag(name = "Account", description = "Settings of the logged-in user: username, email, password, profile, avatar and account deletion")
@RequestMapping("/api/account")
public class AccountController {

    private final AccountService accountService;
    private final AccountDeletionService accountDeletionService;
    private final ProfileService profileService;

    public AccountController(AccountService accountService, AccountDeletionService accountDeletionService,
                             ProfileService profileService) {
        this.accountService = accountService;
        this.accountDeletionService = accountDeletionService;
        this.profileService = profileService;
    }

    /**
     * US-03: saves the description, location and website of the profile (blank fields are cleared). 400 with the
     * field errors if a value is too long or the website is not an http(s) address.
     */
    @Operation(summary = "Update my profile",
            description = "Saves the description, location and website of the profile; blank fields are cleared.")
    @ApiResponse(responseCode = "200", description = "Updated profile")
    @ApiResponse(responseCode = "400", description = "A value is too long or the website is not an http(s) address")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @PutMapping("/profile")
    public ResponseEntity<ProfileResponse> updateProfile(@Valid @RequestBody UpdateProfileRequest request,
                                                         Authentication authentication) {
        return ResponseEntity.ok(profileService.updateProfile(authentication.getName(), request));
    }

    /**
     * US-03: replaces the avatar with a JPG, PNG or WebP image of at most 2 MB (400 otherwise).
     */
    @Operation(summary = "Upload my avatar",
            description = "Replaces the avatar with a JPG, PNG or WebP image of at most 2 MB (multipart part "
                    + "`avatar`).")
    @ApiResponse(responseCode = "200", description = "Profile with the new avatar")
    @ApiResponse(responseCode = "400", description = "Missing file, wrong type or bigger than 2 MB")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @PutMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProfileResponse> updateAvatar(@RequestPart("avatar") MultipartFile avatar,
                                                        Authentication authentication) {
        return ResponseEntity.ok(profileService.updateAvatar(authentication.getName(), avatar));
    }

    // US-03: removes the avatar; the profile shows the initial of the username again
    @Operation(summary = "Remove my avatar", description = "The profile shows the initial of the username again.")
    @ApiResponse(responseCode = "200", description = "Profile without avatar")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @DeleteMapping("/avatar")
    public ResponseEntity<ProfileResponse> deleteAvatar(Authentication authentication) {
        return ResponseEntity.ok(profileService.deleteAvatar(authentication.getName()));
    }

    // 409 if the username is taken
    @Operation(summary = "Change my username",
            description = "Answers with a new session (token and user) that replaces the old one.")
    @ApiResponse(responseCode = "200", description = "New session with the new username")
    @ApiResponse(responseCode = "400", description = "Invalid username")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @ApiResponse(responseCode = "409", description = "The username is taken")
    @PutMapping("/username")
    public ResponseEntity<AuthResponse> changeUsername(@Valid @RequestBody ChangeUsernameRequest request,
                                                       Authentication authentication) {
        return ResponseEntity.ok(accountService.changeUsername(authentication.getName(), request));
    }

    // 409 if another account has the email
    @Operation(summary = "Change my email",
            description = "Answers with a new session (token and user) that replaces the old one.")
    @ApiResponse(responseCode = "200", description = "New session with the new email")
    @ApiResponse(responseCode = "400", description = "Invalid email")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @ApiResponse(responseCode = "409", description = "Another account has the email")
    @PutMapping("/email")
    public ResponseEntity<AuthResponse> changeEmail(@Valid @RequestBody ChangeEmailRequest request,
                                                    Authentication authentication) {
        return ResponseEntity.ok(accountService.changeEmail(authentication.getName(), request));
    }

    // 400 if the current password is missing or wrong
    @Operation(summary = "Change my password",
            description = "Needs the current password. Answers with a new session that replaces the old one.")
    @ApiResponse(responseCode = "200", description = "New session")
    @ApiResponse(responseCode = "400",
            description = "The current password is missing or wrong, or the new one is invalid")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @PutMapping("/password")
    public ResponseEntity<AuthResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                                       Authentication authentication) {
        return ResponseEntity.ok(accountService.changePassword(authentication.getName(), request));
    }

    /**
     * Deletes the account and everything that belongs to it (see AccountDeletionService). 400 if the password (or,
     * for Google accounts without one, the typed username) is missing or wrong. The frontend then logs out.
     */
    @Operation(summary = "Delete my account",
            description = "Deletes the account and everything that belongs to it. Needs the password, or the typed "
                    + "username for Google accounts without one.")
    @ApiResponse(responseCode = "204", description = "Account deleted")
    @ApiResponse(responseCode = "400", description = "The password or the username is missing or wrong")
    @ApiResponse(responseCode = "401", description = "Missing or expired token")
    @DeleteMapping
    public ResponseEntity<Void> deleteAccount(@RequestBody DeleteAccountRequest request, Authentication authentication) {
        accountDeletionService.deleteAccount(authentication.getName(), request);
        return ResponseEntity.noContent().build();
    }
}
