package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.repository.CommentLikeRepository;
import com.tecnocampus.LS2.protube_back.repository.CommentRepository;
import com.tecnocampus.LS2.protube_back.repository.FavouriteRepository;
import com.tecnocampus.LS2.protube_back.repository.RatingRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoViewRepository;
import com.tecnocampus.LS2.protube_back.storage.MediaCleanupEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VideoDeletionServiceTest {

    @Mock
    VideoRepository videoRepository;
    @Mock
    CommentRepository commentRepository;
    @Mock
    CommentLikeRepository commentLikeRepository;
    @Mock
    RatingRepository ratingRepository;
    @Mock
    FavouriteRepository favouriteRepository;
    @Mock
    VideoViewRepository videoViewRepository;
    @Mock
    ApplicationEventPublisher events;

    @InjectMocks
    VideoDeletionService service;

    private static Video video(User uploader) {
        Video video = new Video("upload-1", "Trip", null, "alice", 10, null, null, Instant.now(), "upload-1.mp4",
                "upload-1-thumbnail.jpg");
        video.setUploader(uploader);
        return video;
    }

    private void assertNothingIsDeleted() {
        verifyNoMoreInteractions(videoRepository);
        verifyNoInteractions(commentRepository, commentLikeRepository, ratingRepository, favouriteRepository,
                videoViewRepository, events);
    }

    @Test
    void deletesWhatPointsToTheVideoBeforeTheVideo() {
        Video video = video(new User("alice", "alice@example.com", "hash"));
        when(videoRepository.findByIdForDeletion(7L)).thenReturn(Optional.of(video));

        service.deleteVideo(7L, "alice");

        InOrder order = inOrder(commentLikeRepository, commentRepository, videoRepository);
        order.verify(commentLikeRepository).deleteAllOfVideo(7L);
        order.verify(commentRepository).deleteRepliesByVideoId(7L);
        order.verify(commentRepository).deleteAllOfVideo(7L);
        order.verify(videoRepository).delete(video);
        verify(ratingRepository).deleteAllOfVideo(7L);
        verify(favouriteRepository).deleteAllOfVideo(7L);
        verify(videoViewRepository).deleteAllOfVideo(7L);
        verify(events).publishEvent(MediaCleanupEvent.onCommit(List.of("upload-1.mp4", "upload-1-thumbnail.jpg")));
    }

    @Test
    void onlyTheOwnerCanDeleteIt() {
        when(videoRepository.findByIdForDeletion(7L))
                .thenReturn(Optional.of(video(new User("alice", "alice@example.com", "hash"))));

        VideoAccessDeniedException e = assertThrows(VideoAccessDeniedException.class,
                () -> service.deleteVideo(7L, "bob"));

        assertEquals("You can only delete your own videos (video 7)", e.getMessage());
        verify(videoRepository).findByIdForDeletion(7L);
        assertNothingIsDeleted();
    }

    @Test
    void nobodyCanDeleteAnImportedVideo() {
        when(videoRepository.findByIdForDeletion(7L)).thenReturn(Optional.of(video(null)));

        assertThrows(VideoAccessDeniedException.class, () -> service.deleteVideo(7L, "alice"));

        verify(videoRepository).findByIdForDeletion(7L);
        assertNothingIsDeleted();
    }

    @Test
    void anUnknownVideoIsNotFound() {
        when(videoRepository.findByIdForDeletion(99L)).thenReturn(Optional.empty());

        assertThrows(VideoNotFoundException.class, () -> service.deleteVideo(99L, "alice"));

        verify(videoRepository).findByIdForDeletion(99L);
        assertNothingIsDeleted();
    }
}
