package com.tecnocampus.LS2.protube_back.repository;

import com.tecnocampus.LS2.protube_back.domain.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * HH-108: queries of the token version against the real PostgreSQL. Not {@code @Transactional}: each step runs and
 * commits in its own transaction, like concurrent requests do, and the users are deleted after each test.
 */
@SpringBootTest({
        "pro_tube.store.dir=c:",
        "pro_tube.load_initial_data=false"
})
class UserRepositoryTest {

    private static final int CONCURRENT_REVOCATIONS = 8;

    @Autowired
    UserRepository userRepository;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    PlatformTransactionManager transactionManager;

    private final List<Long> createdUsers = new ArrayList<>();

    @AfterEach
    void deleteUsers() {
        userRepository.deleteAllById(createdUsers);
    }

    private long saveUser(String username) {
        long id = userRepository.save(new User(username, username + "@mail.com", "hash")).getId();
        createdUsers.add(id);
        return id;
    }

    private int increment(long id) {
        return Objects.requireNonNull(transaction.execute(status -> userRepository.incrementTokenVersion(id)));
    }

    @Test
    void incrementTokenVersionAddsOneAndTheNewVersionCanBeRead() {
        long id = saveUser("repo_alice");

        assertEquals(1, increment(id));
        assertEquals(1, increment(id));

        assertEquals(Optional.of(2L), userRepository.findTokenVersionById(id));
    }

    @Test
    void incrementTokenVersionOfAnUnknownUserUpdatesNothing() {
        assertEquals(0, increment(Long.MAX_VALUE));
        assertEquals(Optional.empty(), userRepository.findTokenVersionById(Long.MAX_VALUE));
    }

    @Test
    void concurrentRevocationsNeverLoseAnIncrement() throws Exception {
        long id = saveUser("repo_bob");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_REVOCATIONS);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < CONCURRENT_REVOCATIONS; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return increment(id);
                }));
            }
            start.countDown();
            // A lock problem fails the test instead of hanging the build
            for (Future<Integer> result : results) {
                assertEquals(1, result.get(30, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(Optional.of((long) CONCURRENT_REVOCATIONS), userRepository.findTokenVersionById(id));
    }

    @Test
    void savingAUserLoadedBeforeARevocationDoesNotUndoIt() {
        long id = saveUser("repo_carol");
        TransactionTemplate otherRequest = new TransactionTemplate(transactionManager);
        otherRequest.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        // An email change loads the user (version 0) while a logout on another device commits version 1
        transaction.executeWithoutResult(status -> {
            User user = userRepository.findById(id).orElseThrow();
            otherRequest.executeWithoutResult(other -> userRepository.incrementTokenVersion(id));
            user.changeEmail("carol-new@mail.com");
        });

        // The email change is saved without writing back the version it loaded
        assertEquals(Optional.of(1L), userRepository.findTokenVersionById(id));
        assertEquals("carol-new@mail.com", userRepository.findById(id).orElseThrow().getEmail());
    }

    // Hibernate also flushes before a bulk UPDATE of the same table; flushAutomatically makes it explicit
    @Test
    void incrementSavesThePendingChangesOfTheUserFirst() {
        long id = saveUser("repo_dave");

        transaction.executeWithoutResult(status -> {
            userRepository.findById(id).orElseThrow().changePassword("new-hash");
            userRepository.incrementTokenVersion(id);
        });

        User saved = userRepository.findById(id).orElseThrow();
        assertEquals("new-hash", saved.getPasswordHash());
        assertEquals(1, saved.getTokenVersion());
    }
}
