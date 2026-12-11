package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.repository.CommentLikeRepository;
import com.tecnocampus.LS2.protube_back.repository.CommentRepository;
import com.tecnocampus.LS2.protube_back.repository.FavouriteRepository;
import com.tecnocampus.LS2.protube_back.repository.RatingRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoViewRepository;
import com.tecnocampus.LS2.protube_back.storage.MediaCleanupEvent;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Deletes a video of the logged-in user and everything that only makes sense with it, in one transaction: its tags,
 * its comments with their replies and likes, its ratings, favourites and views, and its files in the store (after the
 * commit, see docs/adr/0003-observer-media-cleanup.md).
 */
@Service
public class VideoDeletionService {

    private final VideoRepository videoRepository;
    private final CommentRepository commentRepository;
    private final CommentLikeRepository commentLikeRepository;
    private final RatingRepository ratingRepository;
    private final FavouriteRepository favouriteRepository;
    private final VideoViewRepository videoViewRepository;
    private final ApplicationEventPublisher events;

    public VideoDeletionService(VideoRepository videoRepository, CommentRepository commentRepository,
                                CommentLikeRepository commentLikeRepository, RatingRepository ratingRepository,
                                FavouriteRepository favouriteRepository, VideoViewRepository videoViewRepository,
                                ApplicationEventPublisher events) {
        this.videoRepository = videoRepository;
        this.commentRepository = commentRepository;
        this.commentLikeRepository = commentLikeRepository;
        this.ratingRepository = ratingRepository;
        this.favouriteRepository = favouriteRepository;
        this.videoViewRepository = videoViewRepository;
        this.events = events;
    }

    /**
     * Only the user who uploaded the video can delete it; imported videos have no owner, so nobody can.
     *
     * @throws VideoNotFoundException     if the video does not exist
     * @throws VideoAccessDeniedException if {@code username} is not the owner
     */
    @Transactional
    @CacheEvict(cacheNames = VideoService.VIDEO_PAGES_CACHE, allEntries = true)
    public void deleteVideo(Long id, String username) {
        Video video = videoRepository.findByIdForDeletion(id).orElseThrow(() -> new VideoNotFoundException(id));
        if (video.getUploader() == null || !video.getUploader().getUsername().equals(username)) {
            throw VideoAccessDeniedException.onDelete(id);
        }

        // What points to a row goes before the row
        commentLikeRepository.deleteAllOfVideo(id);
        commentRepository.deleteRepliesByVideoId(id);
        commentRepository.deleteAllOfVideo(id);
        ratingRepository.deleteAllOfVideo(id);
        favouriteRepository.deleteAllOfVideo(id);
        videoViewRepository.deleteAllOfVideo(id);
        // Removed as an entity so its tags go with it; its comments are already deleted
        videoRepository.delete(video);

        // Deleted after the commit: a rollback must still find the files of the video it brings back
        events.publishEvent(MediaCleanupEvent.onCommit(List.of(video.getVideoFile(), video.getThumbnailFile())));
    }
}
