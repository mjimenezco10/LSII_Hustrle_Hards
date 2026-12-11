package com.tecnocampus.LS2.protube_back.controller;

import com.tecnocampus.LS2.protube_back.domain.Comment;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.domain.VideoCategory;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks GET /api/videos through the real security chain and the in-memory database.
 * Each test runs in a transaction that is rolled back.
 */
@SpringBootTest({
        "pro_tube.store.dir=c:",
        "pro_tube.load_initial_data=false"
})
@AutoConfigureMockMvc
@Transactional
class VideosControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    VideoRepository videoRepository;

    @Autowired
    EntityManager entityManager;

    @BeforeEach
    void setUp() {
        // Saved out of order: video N is published N days after video 0
        for (int n : new int[]{2, 0, 4, 1, 3}) {
            videoRepository.save(new Video(String.valueOf(n), "Video " + n, "Description", "Author " + n, 60 + n,
                    1280, 720, Instant.ofEpochSecond(1700000000L + n * 86400L), n + ".mp4", n + ".webp"));
        }
    }

    @Test
    void returnsTheFirstPageNewestFirst() throws Exception {
        mockMvc.perform(get("/api/videos").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].title").value("Video 4"))
                .andExpect(jsonPath("$.content[0].author").value("Author 4"))
                .andExpect(jsonPath("$.content[0].durationSeconds").value(64))
                .andExpect(jsonPath("$.content[0].thumbnailUrl").value("/media/4.webp"))
                .andExpect(jsonPath("$.content[0].videoUrl").value("/media/4.mp4"))
                .andExpect(jsonPath("$.content[0].publishedAt").value("2023-11-18T22:13:20Z"))
                .andExpect(jsonPath("$.content[0].id").isNumber())
                .andExpect(jsonPath("$.content[1].title").value("Video 3"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    // ADR 0004: an invalid token does not stop the filter chain; the request goes on as a visitor, so a public route
    // still answers (a private one answers 401, see AuthControllerTest)
    @Test
    void aPublicRouteStillAnswersWithAnInvalidToken() throws Exception {
        mockMvc.perform(get("/api/videos").param("size", "2").header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)));
    }

    @Test
    void returnsTheLastPartialPage() throws Exception {
        mockMvc.perform(get("/api/videos").param("page", "2").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("Video 0"));
    }

    @Test
    void usesTwelveVideosPerPageByDefault() throws Exception {
        mockMvc.perform(get("/api/videos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(12))
                .andExpect(jsonPath("$.content", hasSize(5)));
    }

    @Test
    void doesNotExposeEntityFields() throws Exception {
        mockMvc.perform(get("/api/videos"))
                .andExpect(jsonPath("$.content[0].storeId").doesNotExist())
                .andExpect(jsonPath("$.content[0].videoFile").doesNotExist());
    }

    @Test
    void rejectsNegativePage() throws Exception {
        mockMvc.perform(get("/api/videos").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.page").value("Page must be 0 or greater"));
    }

    @Test
    void rejectsZeroSize() throws Exception {
        mockMvc.perform(get("/api/videos").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.size").value("Size must be between 1 and 50"));
    }

    @Test
    void rejectsSizeAboveFifty() throws Exception {
        mockMvc.perform(get("/api/videos").param("size", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.size").value("Size must be between 1 and 50"));
    }

    @Test
    void rejectsNonNumericPage() throws Exception {
        mockMvc.perform(get("/api/videos").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.page").value("Invalid value"));
    }

    @Test
    void returnsTheDetailOfAVideoWithItsCommentsNewestFirst() throws Exception {
        Video video = new Video("10", "Detail", "Long description", "Channel", 75, 1920, 1080,
                Instant.ofEpochSecond(1700000000L), "10.mp4", "10.webp");
        video.addComment(new Comment("ann", "Older", 1, Instant.ofEpochSecond(1700000100L)));
        video.addComment(new Comment("bob", "Newer", 5, Instant.ofEpochSecond(1700000200L)));
        Long id = videoRepository.saveAndFlush(video).getId();
        // Read from the database again, as a real request would, so @OrderBy is applied
        entityManager.clear();

        mockMvc.perform(get("/api/videos/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("Detail"))
                .andExpect(jsonPath("$.description").value("Long description"))
                .andExpect(jsonPath("$.author").value("Channel"))
                .andExpect(jsonPath("$.durationSeconds").value(75))
                .andExpect(jsonPath("$.videoUrl").value("/media/10.mp4"))
                .andExpect(jsonPath("$.thumbnailUrl").value("/media/10.webp"))
                // ISO-8601 string, not a number, so the frontend can parse it with new Date()
                .andExpect(jsonPath("$.publishedAt").value("2023-11-14T22:13:20Z"))
                .andExpect(jsonPath("$.comments[0].publishedAt").value("2023-11-14T22:16:40Z"))
                .andExpect(jsonPath("$.comments", hasSize(2)))
                .andExpect(jsonPath("$.comments[0].author").value("bob"))
                .andExpect(jsonPath("$.comments[0].text").value("Newer"))
                .andExpect(jsonPath("$.comments[0].likeCount").value(5))
                .andExpect(jsonPath("$.comments[1].text").value("Older"))
                .andExpect(jsonPath("$.storeId").doesNotExist())
                .andExpect(jsonPath("$.videoFile").doesNotExist());
    }

    @Test
    void answersNotFoundForAnUnknownVideo() throws Exception {
        mockMvc.perform(get("/api/videos/{id}", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Video 999999 not found"));
    }

    @Test
    void rejectsANonNumericVideoId() throws Exception {
        mockMvc.perform(get("/api/videos/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.id").value("Invalid value"));
    }

    @Nested
    class Search {

        @BeforeEach
        void setUpSearchVideos() {
            // One video per relevance level; the oldest ones would win if the date decided the order
            saveVideo("java-desc", "Music", "Played with java beans", "Someone", 10);
            saveVideo("java-author", "Cooking", "Pasta", "Java Channel", 11);
            saveVideo("java-contains", "Learning Java basics", "Course", "Teacher", 12);
            saveVideo("java-prefix", "Java streams", "Course", "Teacher", 13);
            saveVideo("java-exact", "Java", "Course", "Teacher", 14);
        }

        private Video saveVideo(String storeId, String title, String description, String author, int day) {
            return videoRepository.save(new Video(storeId, title, description, author, 60, 1280, 720,
                    Instant.ofEpochSecond(1700000000L - day * 86400L), storeId + ".mp4", storeId + ".webp"));
        }

        private void saveTagged(String storeId, String title, List<String> tags, VideoCategory category, int day) {
            Video video = saveVideo(storeId, title, null, "Someone", day);
            video.setTags(tags);
            video.setCategory(category);
            videoRepository.save(video);
        }

        @Test
        void findsEveryWordInAnyOrder() throws Exception {
            saveVideo("cat-fun", "Divertit vídeo de gat", null, "Someone", 1);

            mockMvc.perform(get("/api/videos").param("q", "gat divertit"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].title").value("Divertit vídeo de gat"));
        }

        @Test
        void requiresEveryWordSomewhere() throws Exception {
            // "java" alone matches the five videos of setUp, but none of them mentions "kotlin"
            mockMvc.perform(get("/api/videos").param("q", "java kotlin"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }

        @Test
        void wordsMayBeInDifferentFields() throws Exception {
            // "java" is in the author and "pasta" in the description of the same video
            mockMvc.perform(get("/api/videos").param("q", "pasta java"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].title").value("Cooking"));
        }

        @Test
        void findsVideosByTagOnceEvenWithSeveralMatchingTags() throws Exception {
            saveTagged("kittens", "Morning routine", List.of("kitten", "kittens"), null, 1);

            mockMvc.perform(get("/api/videos").param("q", "KITTEN"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].title").value("Morning routine"));
        }

        @Test
        void findsVideosByCategory() throws Exception {
            saveTagged("dog", "My dog", List.of(), VideoCategory.PETS_AND_ANIMALS, 1);

            mockMvc.perform(get("/api/videos").param("q", "animals"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].title").value("My dog"));
        }

        @Test
        void ranksTagsAboveAuthorCategoryAndDescription() throws Exception {
            // Newest first would give the opposite order
            saveVideo("beach-desc", "Holidays", "A day at the beach", "Someone", 1);
            saveTagged("beach-tag", "Summer", List.of("beach"), null, 3);
            saveVideo("beach-author", "Waves", null, "Beach Channel", 2);

            mockMvc.perform(get("/api/videos").param("q", "beach"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(3))
                    .andExpect(jsonPath("$.content[0].title").value("Summer"))
                    .andExpect(jsonPath("$.content[1].title").value("Waves"))
                    .andExpect(jsonPath("$.content[2].title").value("Holidays"));
        }

        @Test
        void ranksAVideoWithEveryWordInTheTitleFirst() throws Exception {
            saveTagged("surf-tags", "Lessons", List.of("surf", "school"), null, 1);
            saveVideo("surf-title", "School of surf", null, "Someone", 2);

            mockMvc.perform(get("/api/videos").param("q", "surf school"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].title").value("School of surf"))
                    .andExpect(jsonPath("$.content[1].title").value("Lessons"));
        }

        @Test
        void escapesWildcardsInEveryWord() throws Exception {
            saveVideo("percent", "100% java", null, "Someone", 1);

            mockMvc.perform(get("/api/videos").param("q", "java 100%"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1));
            mockMvc.perform(get("/api/videos").param("q", "java _"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }

        @Test
        void returnsMatchingVideosRankedByRelevance() throws Exception {
            mockMvc.perform(get("/api/videos").param("q", "java"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(5))
                    .andExpect(jsonPath("$.content[0].title").value("Java"))
                    .andExpect(jsonPath("$.content[1].title").value("Java streams"))
                    .andExpect(jsonPath("$.content[2].title").value("Learning Java basics"))
                    .andExpect(jsonPath("$.content[3].title").value("Cooking"))
                    .andExpect(jsonPath("$.content[4].title").value("Music"));
        }

        @Test
        void ignoresCaseAndSurroundingSpaces() throws Exception {
            mockMvc.perform(get("/api/videos").param("q", "  JAVA STREAMS "))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].title").value("Java streams"));
        }

        @Test
        void paginatesTheResults() throws Exception {
            mockMvc.perform(get("/api/videos").param("q", "java").param("page", "1").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(2)))
                    .andExpect(jsonPath("$.content[0].title").value("Learning Java basics"))
                    .andExpect(jsonPath("$.totalElements").value(5))
                    .andExpect(jsonPath("$.totalPages").value(3));
        }

        @Test
        void returnsAnEmptyPageWhenNothingMatches() throws Exception {
            mockMvc.perform(get("/api/videos").param("q", "kotlin"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(0)))
                    .andExpect(jsonPath("$.totalElements").value(0));
        }

        @Test
        void treatsLikeWildcardsAsPlainText() throws Exception {
            mockMvc.perform(get("/api/videos").param("q", "%"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }

        @Test
        void returnsTheWholeListForABlankQuery() throws Exception {
            mockMvc.perform(get("/api/videos").param("q", "   "))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(10))
                    .andExpect(jsonPath("$.content[0].title").value("Video 4"));
        }

        @Test
        void rejectsATooLongQuery() throws Exception {
            mockMvc.perform(get("/api/videos").param("q", "a".repeat(101)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.q").value("Search text must be at most 100 characters"));
        }
    }
}
