package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.controller.dto.PageResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.UpdateVideoRequest;
import com.tecnocampus.LS2.protube_back.controller.dto.VideoDetailResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.VideoSummaryResponse;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.repository.CommentLikeRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class VideoService {

    /**
     * Pages of GET /api/videos (list and search results), see CacheConfig. Every change to the videos shown in a page
     * (upload, edit, author rename, deletion) removes all of them.
     */
    public static final String VIDEO_PAGES_CACHE = "videoPages";

    // US-08: words of a search beyond this number are ignored
    static final int MAX_SEARCH_WORDS = 10;

    // Newest first; the id breaks ties so pages never repeat or skip videos with the same date
    static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id"));

    private final VideoRepository videoRepository;
    private final CommentLikeRepository commentLikeRepository;

    public VideoService(VideoRepository videoRepository, CommentLikeRepository commentLikeRepository) {
        this.videoRepository = videoRepository;
        this.commentLikeRepository = commentLikeRepository;
    }

    /**
     * US-04: one page of the video list, newest first.
     */
    @Transactional(readOnly = true)
    public PageResponse<VideoSummaryResponse> getVideos(int page, int size) {
        return PageResponse.from(videoRepository.findAll(PageRequest.of(page, size, NEWEST_FIRST))
                .map(VideoSummaryResponse::from));
    }

    /**
     * US-05: one video with its comments. Read in a transaction so the lazy comments can be loaded.
     * US-10: {@code viewer} is the username of the logged-in user, or null for an anonymous visitor; it marks the
     * comments that user likes.
     */
    @Transactional(readOnly = true)
    public VideoDetailResponse getVideo(Long id, String viewer) {
        Video video = videoRepository.findById(id).orElseThrow(() -> new VideoNotFoundException(id));
        Set<Long> likedCommentIds = viewer == null ? Set.of() : commentLikeRepository.findLikedCommentIds(id, viewer);
        return VideoDetailResponse.from(video, likedCommentIds);
    }

    /**
     * US-07: replaces the title, description, tags, category and age restriction of a video. Only the user who
     * uploaded it can do it; imported videos have no owner, so nobody can edit them.
     *
     * @throws VideoNotFoundException     if the video does not exist
     * @throws VideoAccessDeniedException if {@code username} is not the owner
     */
    @Transactional
    @CacheEvict(cacheNames = VIDEO_PAGES_CACHE, allEntries = true)
    public VideoDetailResponse updateVideo(Long id, String username, UpdateVideoRequest request) {
        Video video = videoRepository.findById(id).orElseThrow(() -> new VideoNotFoundException(id));
        if (video.getUploader() == null || !video.getUploader().getUsername().equals(username)) {
            throw new VideoAccessDeniedException(id);
        }

        video.setTitle(request.title().trim());
        video.setDescription(request.description() == null || request.description().isBlank()
                ? null : request.description().strip());
        video.setTags(VideoTags.normalize(request.tags()));
        video.setCategory(request.category());
        video.setAgeRestricted(request.ageRestricted());
        return VideoDetailResponse.from(video);
    }

    /**
     * US-08: one page of the videos matching {@code query}, most relevant first. Every word of the query must appear
     * in the title, a tag, the author, the category or the description, in any order (see
     * {@code VideoSearchRepositoryImpl} for the ranking). A blank query is not an error: it
     * returns the whole list, as {@link #getVideos(int, int)} (team decision for the empty search).
     * The pages are cached by page, size and trimmed query (a blank query shares the key of the list).
     */
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = VIDEO_PAGES_CACHE,
            key = "#page + ':' + #size + ':' + (#query == null ? '' : #query.trim())")
    public PageResponse<VideoSummaryResponse> searchVideos(String query, int page, int size) {
        if (query == null || query.isBlank()) {
            return getVideos(page, size);
        }

        // The whole text, with single spaces between its words, ranks the titles that match it as typed
        List<String> words = splitWords(query);
        String phrase = String.join(" ", words);
        // The ORDER BY of the query already ranks the results, so the page request is unsorted
        return PageResponse.from(videoRepository.search(escapeLike(phrase),
                        searchWords(words).stream().map(VideoService::escapeLike).toList(), PageRequest.of(page, size))
                .map(VideoSummaryResponse::from));
    }

    // Any whitespace separates words, also tabs and non-breaking spaces ((?U): Unicode whitespace)
    static List<String> splitWords(String text) {
        return Arrays.stream(text.split("(?U)\\s+")).filter(word -> !word.isEmpty()).toList();
    }

    /**
     * US-08: the words of a search, each of which must appear in some field of a video: without repeated words
     * (ignoring case), at most {@link #MAX_SEARCH_WORDS} so a long text cannot build a huge query.
     */
    static List<String> searchWords(List<String> words) {
        Set<String> seen = new HashSet<>();
        return words.stream()
                .filter(word -> seen.add(word.toLowerCase(Locale.ROOT)))
                .limit(MAX_SEARCH_WORDS)
                .toList();
    }

    // Makes %, _ and \ typed by the user match literally instead of acting as LIKE wildcards
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
