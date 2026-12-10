package com.tecnocampus.LS2.protube_back.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false, unique = true)
    private String email;

    // Only the BCrypt hash is stored, never the plain password
    @Column(nullable = false)
    private String passwordHash;

    // False for accounts created with "Sign in with Google" (they get a random password nobody knows) until the user
    // sets one in the settings. The default fills the rows that existed before this column
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean passwordSet = true;

    // Subject ("sub") of the linked Google account: keeps Google login working after the user changes the email
    @Column(unique = true)
    private String googleId;

    @Column(nullable = false)
    private Instant createdAt;

    // US-02: copied into every session token (claim "ver"). Increasing it revokes every token issued before (logout,
    // password change). The default fills the rows that existed before this column. Not updatable: only the atomic
    // UPDATE of UserRepository#incrementTokenVersion changes it (HH-108), so saving the entity never writes back an
    // older version over a concurrent increment
    @Column(nullable = false, updatable = false, columnDefinition = "bigint default 0")
    private long tokenVersion;

    // US-03: public profile. All optional, so the rows that existed before these columns stay valid
    @Column(length = 500)
    private String description;

    @Column(length = 100)
    private String location;

    @Column(length = 200)
    private String website;

    // Path of the avatar image relative to the video store, e.g. avatars/<uuid>.webp (served under /media/)
    private String avatarFile;

    protected User() {
        // Required by JPA
    }

    public User(String username, String email, String passwordHash) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isPasswordSet() {
        return passwordSet;
    }

    public String getGoogleId() {
        return googleId;
    }

    /**
     * Account created with "Sign in with Google": its random password is not marked as set.
     */
    public static User fromGoogle(String username, String email, String randomPasswordHash, String googleId) {
        User user = new User(username, email, randomPasswordHash);
        user.passwordSet = false;
        user.googleId = googleId;
        return user;
    }

    public void linkGoogleAccount(String googleId) {
        this.googleId = googleId;
    }

    public void changeUsername(String username) {
        this.username = username;
    }

    public void changeEmail(String email) {
        this.email = email;
    }

    /**
     * The caller must also revoke every session of the user
     * ({@link com.tecnocampus.LS2.protube_back.services.SessionService#revokeTokens(long)}), so whoever knew the old
     * password loses access, and give a new session to the device that made the change.
     */
    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.passwordSet = true;
    }

    /**
     * Token version when the user was loaded. After
     * {@link com.tecnocampus.LS2.protube_back.services.SessionService#revokeTokens(long)} use the version it returns:
     * the increment is done in the database and this field is not updated by it.
     */
    public long getTokenVersion() {
        return tokenVersion;
    }

    public String getDescription() {
        return description;
    }

    public String getLocation() {
        return location;
    }

    public String getWebsite() {
        return website;
    }

    public String getAvatarFile() {
        return avatarFile;
    }

    /**
     * US-03: replaces the editable fields of the profile; null clears a field.
     */
    public void updateProfile(String description, String location, String website) {
        this.description = description;
        this.location = location;
        this.website = website;
    }

    public void changeAvatar(String avatarFile) {
        this.avatarFile = avatarFile;
    }
}
