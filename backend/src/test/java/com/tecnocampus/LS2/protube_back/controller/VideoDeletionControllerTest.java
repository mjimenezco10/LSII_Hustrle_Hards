package com.tecnocampus.LS2.protube_back.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import com.tecnocampus.LS2.protube_back.services.JwtService;
import com.tecnocampus.LS2.protube_back.services.VideoDeletionService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks DELETE /api/videos/{id} through the real security chain, with real commits: the database checks the foreign
 * keys and the files are only deleted once the transaction is committed. Not {@code @Transactional}, so every test
 * removes its data.
 */
@SpringBootTest("pro_tube.load_initial_data=false")
@AutoConfigureMockMvc
class VideoDeletionControllerTest {

    private static final Path STORE = createStore();
    private static final List<String> DEPENDENT_TABLES = List.of("comment_likes", "comments", "video_ratings",
            "favourites", "video_views", "video_tags");

    @DynamicPropertySource
    static void store(DynamicPropertyRegistry registry) {
        registry.add("pro_tube.store.dir", () -> STORE + "/");
    }

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ObjectMapper objectMapper;
    @Autowired
    UserRepository userRepository;
    @Autowired
    VideoRepository videoRepository;
    @Autowired
    VideoDeletionService videoDeletionService;
    @Autowired
    JwtService jwtService;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PlatformTransactionManager transactionManager;

    Long videoId;
    Long otherVideoId;

    private static Path createStore() {
        try {
            return Files.createTempDirectory("video-deletion");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @AfterAll
    static void deleteStore() throws IOException {
        FileSystemUtils.deleteRecursively(STORE);
    }

    @BeforeEach
    void setUp() throws IOException {
        User alice = userRepository.save(new User("alice", "alice@example.com", "hash"));
        userRepository.save(new User("bob", "bob@example.com", "hash"));
        videoId = saveVideo("mine", alice);
        otherVideoId = saveVideo("imported", null);
    }

    @AfterEach
    void cleanUp() throws IOException {
        jdbc.execute("TRUNCATE users, videos CASCADE");
        FileSystemUtils.deleteRecursively(STORE);
    }

    private Long saveVideo(String storeId, User uploader) throws IOException {
        Files.createDirectories(STORE);
        Files.writeString(STORE.resolve(storeId + ".mp4"), "video");
        Files.writeString(STORE.resolve(storeId + ".webp"), "thumbnail");
        Video video = new Video(storeId, storeId, null, "alice", 60, null, null, Instant.now(), storeId + ".mp4",
                storeId + ".webp");
        video.setUploader(uploader);
        video.setTags(List.of("beach", "sea"));
        return videoRepository.save(video).getId();
    }

    private static Set<String> storedFiles() {
        try (Stream<Path> files = Files.list(STORE)) {
            return files.map(file -> file.getFileName().toString()).collect(Collectors.toSet());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ResultActions as(String username, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request
                .header("Authorization", "Bearer " + TestSessions.accessToken(jwtService, userRepository, username))
                .contentType(MediaType.APPLICATION_JSON));
    }

    private long comment(String username, String path) throws Exception {
        String body = as(username, post(path).content("{\"text\": \"Nice\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    /** Everything that can depend on a video: a comment with a reply, both liked, a rating, a favourite and a view. */
    private void addActivityTo(Long id) throws Exception {
        String comments = "/api/videos/" + id + "/comments";
        long commentId = comment("bob", comments);
        long replyId = comment("alice", comments + "/" + commentId + "/replies");
        as("alice", put(comments + "/" + commentId + "/like")).andExpect(status().isOk());
        as("bob", put(comments + "/" + replyId + "/like")).andExpect(status().isOk());
        as("bob", put("/api/videos/" + id + "/rating").content("{\"score\": 5}")).andExpect(status().isOk());
        as("bob", put("/api/favourites/" + id)).andExpect(status().isOk());
        as("bob", post("/api/videos/" + id + "/views")).andExpect(status().isNoContent());
    }

    private List<Integer> countDependentRows() {
        return DEPENDENT_TABLES.stream()
                .map(table -> jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class))
                .toList();
    }

    @Test
    void theOwnerDeletesTheVideoWithEverythingThatDependsOnIt() throws Exception {
        addActivityTo(otherVideoId);
        // One row per activity (two likes, comments and tags): what the other video must keep
        List<Integer> rowsOfTheOtherVideo = List.of(2, 2, 1, 1, 1, 2);
        addActivityTo(videoId);

        as("alice", delete("/api/videos/" + videoId)).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/videos/" + videoId)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/videos"))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(otherVideoId));
        assertEquals(rowsOfTheOtherVideo, countDependentRows());
        assertEquals(Set.of("imported.mp4", "imported.webp"), storedFiles());
        // Already deleted
        as("alice", delete("/api/videos/" + videoId)).andExpect(status().isNotFound());
    }

    @Test
    void theFilesAreDeletedOnlyAfterTheCommit() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            videoDeletionService.deleteVideo(videoId, "alice");
            assertEquals(4, storedFiles().size());
        });

        assertEquals(Set.of("imported.mp4", "imported.webp"), storedFiles());
    }

    @Test
    void aFailedTransactionKeepsTheVideoItsActivityAndItsFiles() throws Exception {
        addActivityTo(videoId);
        List<Integer> before = countDependentRows();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            videoDeletionService.deleteVideo(videoId, "alice");
            status.setRollbackOnly();
        });

        assertTrue(videoRepository.existsById(videoId));
        assertEquals(before, countDependentRows());
        assertEquals(4, storedFiles().size());
    }

    // Without the lock, a view added between deleting the views and the video would make the deletion fail
    @Test
    void nothingCanBeAddedToAVideoWhileItIsDeleted() {
        TransactionTemplate otherUser = new TransactionTemplate(transactionManager);
        otherUser.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            videoDeletionService.deleteVideo(videoId, "alice");
            UncategorizedSQLException e = assertThrows(UncategorizedSQLException.class,
                    () -> otherUser.executeWithoutResult(inner -> {
                        jdbc.execute("SET LOCAL lock_timeout = '200ms'");
                        jdbc.update("INSERT INTO video_views (video_id, viewed_at) VALUES (?, now())", videoId);
                    }));
            // lock_not_available: the view was waiting for the lock
            assertEquals("55P03", e.getSQLException().getSQLState());
        });
    }

    @Test
    void anotherUserCannotDeleteTheVideo() throws Exception {
        as("bob", delete("/api/videos/" + videoId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You can only delete your own videos (video " + videoId + ")"));

        assertTrue(videoRepository.existsById(videoId));
        assertEquals(4, storedFiles().size());
    }

    @Test
    void theErrorIsTranslated() throws Exception {
        as("bob", delete("/api/videos/" + videoId).header("Accept-Language", "es"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("Solo puedes borrar tus propios vídeos (vídeo " + videoId + ")"));
    }

    @Test
    void nobodyCanDeleteAnImportedVideo() throws Exception {
        as("alice", delete("/api/videos/" + otherVideoId)).andExpect(status().isForbidden());

        assertTrue(videoRepository.existsById(otherVideoId));
    }

    @Test
    void anonymousVisitorsCannotDeleteVideos() throws Exception {
        mockMvc.perform(delete("/api/videos/" + videoId)).andExpect(status().isUnauthorized());

        assertTrue(videoRepository.existsById(videoId));
    }

    @Test
    void answers404ForAVideoThatDoesNotExist() throws Exception {
        as("alice", delete("/api/videos/999999")).andExpect(status().isNotFound());
    }
}
