package com.tecnocampus.LS2.protube_back.repository;

import com.tecnocampus.LS2.protube_back.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    // Emails are saved in lower case; ignoring the case also catches rows saved before that rule
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    Optional<User> findByGoogleId(String googleId);

    // Read on every authenticated request: only the version, without loading the whole user. Empty if the user was
    // deleted (no such id) or renamed (the id has another username)
    @Query("SELECT u.tokenVersion FROM User u WHERE u.id = :id AND u.username = :username")
    Optional<Long> findTokenVersion(@Param("id") long id, @Param("username") String username);

    @Query("SELECT u.tokenVersion FROM User u WHERE u.id = :id")
    Optional<Long> findTokenVersionById(@Param("id") long id);

    /**
     * HH-108: increments the token version in one statement, so concurrent revocations (a logout and a password change
     * on two devices) all apply: the database locks the row until the commit and the second one increments the value
     * written by the first. Pending changes (e.g. a new password) are flushed before, so they are never lost, and the
     * persistence context is cleared after, so no entity loaded in this transaction keeps the old version (they are
     * detached: read the new version with {@link #findTokenVersionById(long)}).
     *
     * @return the number of users updated (0 if the user no longer exists)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE User u SET u.tokenVersion = u.tokenVersion + 1 WHERE u.id = :id")
    int incrementTokenVersion(@Param("id") long id);
}
