package com.tecnocampus.LS2.protube_back.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tecnocampus.LS2.protube_back.domain.Comment;
import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import com.tecnocampus.LS2.protube_back.services.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks PUT and DELETE /api/videos/{videoId}/comments/{commentId} through the real security chain and the database.
 * Each test runs in a transaction that is rolled back.
 */
@SpringBootTest({
        "pro_tube.store.dir=c:",
        "pro_tube.load_initial_data=false"
})
@AutoConfigureMockMvc
@Transactional
class CommentEditDeleteControllerTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ObjectMapper objectMapper;
    @Autowired
    VideoRepository videoRepository;
    @Autowired
    UserRepository userRepository;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    JwtService jwtService;
    @Autowired
    EntityManager entityManager;
    @Autowired
    JdbcTemplate jdbc;

    Long videoId;
    Long otherVideoId;
    Long importedCommentId;
    /** Written by Alice. */
    Long commentId;

    @BeforeEach
    void setUp() throws Exception {
        User alice = userRepository.save(new User("alice", "alice@example.com", "hash"));
        userRepository.save(new User("bob", "bob@example.com", passwordEncoder.encode("password123")));
        Video video = new Video("abc", "Uptown Funk", null, "alice", 79, null, null,
                Instant.parse("2014-11-19T13:20:18Z"), "0.mp4", "0.webp");
        video.setUploader(alice);
        // Imported from the store: its author is only a name, not the account
        Comment imported = new Comment("alice", "Imported", 2, Instant.parse("2015-01-01T00:00:00Z"));
        video.addComment(imported);
        videoId = videoRepository.save(video).getId();
        importedCommentId = imported.getId();
        otherVideoId = videoRepository.save(new Video("def", "Other", null, "Someone", 10, null, null,
                Instant.parse("2015-01-01T00:00:00Z"), "1.mp4", "1.webp")).getId();
        flushAndClear();
        commentId = write("alice", "");
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private ResultActions as(String username, MockHttpServletRequestBuilder request) throws Exception {
        ResultActions result = mockMvc.perform(request
                .header("Authorization", "Bearer " + TestSessions.accessToken(jwtService, userRepository, username))
                .contentType(MediaType.APPLICATION_JSON));
        // Each request reads the database, not the objects of the previous one
        flushAndClear();
        return result;
    }

    /** Comments on the video, or replies with {@code path} "/{id}/replies". Returns the id. */
    private Long write(String username, String path) throws Exception {
        String body = as(username, post("/api/videos/" + videoId + "/comments" + path).content(text("Great song")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    private Long replyTo(Long comment, String username) throws Exception {
        return write(username, "/" + comment + "/replies");
    }

    private String text(String text) throws Exception {
        return objectMapper.writeValueAsString(Map.of("text", text));
    }

    private String path(Long comment) {
        return "/api/videos/" + videoId + "/comments/" + comment;
    }

    private ResultActions readVideo() throws Exception {
        return mockMvc.perform(get("/api/videos/" + videoId)).andExpect(status().isOk());
    }

    // ===== Edit =====

    @Test
    void theAuthorEditsACommentAndItIsShownAsEdited() throws Exception {
        readVideo().andExpect(jsonPath("$.comments[0].username").value("alice"))
                .andExpect(jsonPath("$.comments[0].edited").value(false))
                .andExpect(jsonPath("$.comments[1].username").value(nullValue()));
        as("alice", put(path(commentId) + "/like")).andExpect(status().isOk());

        as("alice", put(path(commentId)).content(text("  Even better  ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(commentId))
                .andExpect(jsonPath("$.text").value("Even better"))
                .andExpect(jsonPath("$.edited").value(true))
                .andExpect(jsonPath("$.likeCount").value(1))
                .andExpect(jsonPath("$.likedByMe").value(true));

        readVideo().andExpect(jsonPath("$.comments[0].text").value("Even better"))
                .andExpect(jsonPath("$.comments[0].edited").value(true))
                .andExpect(jsonPath("$.comments[0].likeCount").value(1));
    }

    @Test
    void theAuthorEditsAReply() throws Exception {
        Long reply = replyTo(commentId, "bob");

        as("bob", put(path(reply)).content(text("Agreed"))).andExpect(status().isOk());

        readVideo().andExpect(jsonPath("$.comments[0].edited").value(false))
                .andExpect(jsonPath("$.comments[0].replies[0].text").value("Agreed"))
                .andExpect(jsonPath("$.comments[0].replies[0].edited").value(true));
    }

    @Test
    void anEditHasTheSameValidationAsANewComment() throws Exception {
        as("alice", put(path(commentId)).content(text("   ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.text").value("Comment is required"));
        as("alice", put(path(commentId)).content(text("a".repeat(1001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.text").value("Comment must be at most 1000 characters"));

        readVideo().andExpect(jsonPath("$.comments[0].text").value("Great song"));
    }

    // ===== Delete =====

    @Test
    void aCommentWithoutRepliesIsReallyDeletedWithItsLikes() throws Exception {
        as("bob", put(path(commentId) + "/like")).andExpect(status().isOk());

        as("alice", delete(path(commentId))).andExpect(status().isNoContent());

        readVideo().andExpect(jsonPath("$.comments", hasSize(1)))
                .andExpect(jsonPath("$.comments[0].text").value("Imported"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM comment_likes", Integer.class));
        as("alice", delete(path(commentId))).andExpect(status().isNotFound());
    }

    @Test
    void aCommentWithRepliesStaysWithoutItsTextItsAuthorNorItsLikes() throws Exception {
        replyTo(commentId, "bob");
        as("bob", put(path(commentId) + "/like")).andExpect(status().isOk());
        as("alice", put(path(commentId)).content(text("A secret"))).andExpect(status().isOk());

        as("alice", delete(path(commentId))).andExpect(status().isNoContent());

        readVideo().andExpect(jsonPath("$.comments", hasSize(2)))
                .andExpect(jsonPath("$.comments[0].deleted").value(true))
                .andExpect(jsonPath("$.comments[0].text").value(""))
                .andExpect(jsonPath("$.comments[0].author").value(""))
                .andExpect(jsonPath("$.comments[0].username").value(nullValue()))
                .andExpect(jsonPath("$.comments[0].edited").value(false))
                .andExpect(jsonPath("$.comments[0].likeCount").value(0))
                .andExpect(jsonPath("$.comments[0].replies[0].author").value("bob"));
        // Nothing is hidden in the database either
        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM comments WHERE id = ?", commentId);
        assertEquals("", row.get("text"));
        assertEquals("", row.get("author"));
        assertNull(row.get("user_id"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM comment_likes", Integer.class));
    }

    @Test
    void aDeletedCommentCannotBeEditedLikedRepliedToNorDeletedAgain() throws Exception {
        Long reply = replyTo(commentId, "bob");
        as("alice", delete(path(commentId))).andExpect(status().isNoContent());

        as("alice", put(path(commentId)).content(text("Back"))).andExpect(status().isNotFound());
        as("alice", delete(path(commentId))).andExpect(status().isNotFound());
        as("bob", put(path(commentId) + "/like")).andExpect(status().isNotFound());
        as("bob", delete(path(commentId) + "/like")).andExpect(status().isNotFound());
        as("bob", post(path(commentId) + "/replies").content(text("Hi"))).andExpect(status().isNotFound());
        // A reply to its reply would also be attached to the deleted comment
        as("bob", post(path(reply) + "/replies").content(text("Hi"))).andExpect(status().isNotFound());
    }

    @Test
    void aDeletedCommentDisappearsWithItsLastReply() throws Exception {
        Long first = replyTo(commentId, "bob");
        Long second = replyTo(commentId, "bob");
        as("alice", delete(path(commentId))).andExpect(status().isNoContent());

        as("bob", delete(path(first))).andExpect(status().isNoContent());
        readVideo().andExpect(jsonPath("$.comments", hasSize(2)))
                .andExpect(jsonPath("$.comments[0].replies", hasSize(1)));

        as("bob", delete(path(second))).andExpect(status().isNoContent());
        readVideo().andExpect(jsonPath("$.comments", hasSize(1)))
                .andExpect(jsonPath("$.comments[0].text").value("Imported"));
    }

    @Test
    void aDeletedCommentLeftWithoutRepliesIsNotShown() throws Exception {
        jdbc.update("UPDATE comments SET deleted_at = now(), text = '', author = '', user_id = NULL WHERE id = ?",
                commentId);

        readVideo().andExpect(jsonPath("$.comments", hasSize(1)))
                .andExpect(jsonPath("$.comments[0].text").value("Imported"));
    }

    @Test
    void deletingTheLastReplyKeepsACommentThatWasNotDeleted() throws Exception {
        Long reply = replyTo(commentId, "bob");

        as("bob", delete(path(reply))).andExpect(status().isNoContent());

        readVideo().andExpect(jsonPath("$.comments[0].text").value("Great song"))
                .andExpect(jsonPath("$.comments[0].replies", hasSize(0)));
    }

    @Test
    void aDeletedCommentAlsoDisappearsWhenTheAccountOfItsLastReplyIsDeleted() throws Exception {
        replyTo(commentId, "bob");
        as("alice", delete(path(commentId))).andExpect(status().isNoContent());

        as("bob", delete("/api/account").content("{\"password\": \"password123\"}"))
                .andExpect(status().isNoContent());

        readVideo().andExpect(jsonPath("$.comments", hasSize(1)));
    }

    @Test
    void aDeletedCommentDoesNotCountInTheAnalytics() throws Exception {
        replyTo(commentId, "bob");
        as("alice", get("/api/analytics")).andExpect(jsonPath("$.totalComments").value(3));

        as("alice", delete(path(commentId))).andExpect(status().isNoContent());

        as("alice", get("/api/analytics")).andExpect(jsonPath("$.totalComments").value(2));
    }

    // ===== Access =====

    @Test
    void anotherUserCannotEditNorDeleteTheComment() throws Exception {
        as("bob", put(path(commentId)).content(text("Hacked")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("You can only edit or delete your own comments (comment " + commentId + ")"));
        as("bob", delete(path(commentId)).header("Accept-Language", "ca"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("Només pots editar o esborrar els teus comentaris (comentari " + commentId + ")"));

        readVideo().andExpect(jsonPath("$.comments[0].text").value("Great song"));
    }

    @Test
    void nobodyCanChangeAnImportedCommentEvenWithTheNameOfItsAuthor() throws Exception {
        as("alice", put(path(importedCommentId)).content(text("Mine"))).andExpect(status().isForbidden());
        as("alice", delete(path(importedCommentId))).andExpect(status().isForbidden());
    }

    @Test
    void anonymousVisitorsCannotChangeComments() throws Exception {
        mockMvc.perform(put(path(commentId)).contentType(MediaType.APPLICATION_JSON).content(text("Hi")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(path(commentId))).andExpect(status().isUnauthorized());
    }

    @Test
    void answersNotFoundForAnUnknownVideoOrComment() throws Exception {
        as("alice", put(path(999_999L)).content(text("Hi"))).andExpect(status().isNotFound());
        as("alice", delete(path(999_999L))).andExpect(status().isNotFound());
        as("alice", delete("/api/videos/999999/comments/" + commentId)).andExpect(status().isNotFound());
        // The comment exists, but on another video
        as("alice", delete("/api/videos/" + otherVideoId + "/comments/" + commentId))
                .andExpect(status().isNotFound());
    }
}
