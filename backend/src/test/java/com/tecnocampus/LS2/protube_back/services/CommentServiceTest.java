package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.controller.dto.CommentLikeResponse;
import com.tecnocampus.LS2.protube_back.controller.dto.CommentResponse;
import com.tecnocampus.LS2.protube_back.domain.Comment;
import com.tecnocampus.LS2.protube_back.domain.CommentLike;
import com.tecnocampus.LS2.protube_back.domain.User;
import com.tecnocampus.LS2.protube_back.domain.Video;
import com.tecnocampus.LS2.protube_back.repository.CommentLikeRepository;
import com.tecnocampus.LS2.protube_back.repository.CommentRepository;
import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import com.tecnocampus.LS2.protube_back.repository.VideoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    VideoRepository videoRepository;

    @Mock
    UserRepository userRepository;

    @Mock
    CommentRepository commentRepository;

    @Mock
    CommentLikeRepository commentLikeRepository;

    @InjectMocks
    CommentService commentService;

    // Every comment is a top-level one unless a test says otherwise
    @BeforeEach
    void everyCommentIsTopLevel() {
        lenient().when(commentRepository.findThreadId(anyLong(), anyLong()))
                .thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));
    }

    private static Video video() {
        return new Video("abc", "Uptown Funk", null, "Mark Ronson", 79, null, null,
                Instant.parse("2014-11-19T13:20:18Z"), "0.mp4", "0.webp");
    }

    @Test
    void savesTheTrimmedCommentOfTheUserDatedNowWithoutLikes() {
        Video video = video();
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video));
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(new User("alice", "alice@example.com", "hash")));
        when(commentRepository.save(any(Comment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Instant before = Instant.now();

        CommentResponse response = commentService.addComment(5L, "alice", "  Great song!  ");

        ArgumentCaptor<Comment> saved = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(saved.capture());
        Comment comment = saved.getValue();
        assertEquals("alice", comment.getAuthor());
        // Linked to the account, so it is renamed and deleted with it
        assertEquals("alice", comment.getUser().getUsername());
        assertEquals("Great song!", comment.getText());
        assertEquals(0, comment.getLikeCount());
        assertFalse(comment.getPublishedAt().isBefore(before));
        assertSame(video, comment.getVideo());
        assertTrue(video.getComments().contains(comment));

        assertEquals("alice", response.author());
        assertEquals("Great song!", response.text());
        assertEquals(0, response.likeCount());
        assertEquals(comment.getPublishedAt(), response.publishedAt());
    }

    @Test
    void throwsWhenTheVideoDoesNotExist() {
        when(videoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(VideoNotFoundException.class, () -> commentService.addComment(99L, "alice", "Hi"));
        verify(commentRepository, never()).save(any());
    }

    @Test
    void throwsWhenTheUserOfTheTokenNoLongerExists() {
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video()));
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> commentService.addComment(5L, "ghost", "Hi"));
        verify(commentRepository, never()).save(any());
    }

    // ===== US-10: replies =====

    @Test
    void savesTheTrimmedReplyNestedUnderTheComment() {
        Video video = video();
        Comment comment = new Comment("bob", "Nice", 0, Instant.parse("2020-01-01T00:00:00Z"));
        video.addComment(comment);
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video));
        when(commentRepository.findByIdAndVideoId(3L, 5L)).thenReturn(Optional.of(comment));
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(new User("alice", "alice@example.com", "hash")));
        when(commentRepository.save(any(Comment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CommentResponse response = commentService.addReply(5L, 3L, "alice", "  Agree!  ");

        ArgumentCaptor<Comment> saved = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(saved.capture());
        Comment reply = saved.getValue();
        assertEquals("alice", reply.getAuthor());
        assertEquals("alice", reply.getUser().getUsername());
        assertEquals("Agree!", reply.getText());
        assertEquals(0, reply.getLikeCount());
        assertSame(comment, reply.getParent());
        assertSame(video, reply.getVideo());
        assertTrue(comment.getReplies().contains(reply));
        assertEquals("Agree!", response.text());
        assertFalse(response.likedByMe());
    }

    @Test
    void attachesAReplyToAReplyToTheTopLevelComment() {
        Video video = video();
        Comment comment = new Comment("bob", "Nice", 0, Instant.parse("2020-01-01T00:00:00Z"));
        Comment firstReply = new Comment("carol", "Agree", 0, Instant.parse("2020-01-02T00:00:00Z"));
        video.addComment(comment);
        video.addComment(firstReply);
        comment.addReply(firstReply);
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video));
        when(commentRepository.findByIdAndVideoId(4L, 5L)).thenReturn(Optional.of(firstReply));
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(new User("alice", "alice@example.com", "hash")));
        when(commentRepository.save(any(Comment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        commentService.addReply(5L, 4L, "alice", "Me too");

        ArgumentCaptor<Comment> saved = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(saved.capture());
        assertSame(comment, saved.getValue().getParent());
        assertEquals(2, comment.getReplies().size());
        assertTrue(firstReply.getReplies().isEmpty());
    }

    @Test
    void replyThrowsWhenTheVideoDoesNotExist() {
        when(videoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(VideoNotFoundException.class, () -> commentService.addReply(99L, 3L, "alice", "Hi"));
        verify(commentRepository, never()).save(any());
    }

    @Test
    void replyThrowsWhenTheCommentIsNotOfTheVideo() {
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video()));
        when(commentRepository.findByIdAndVideoId(3L, 5L)).thenReturn(Optional.empty());

        CommentNotFoundException e = assertThrows(CommentNotFoundException.class,
                () -> commentService.addReply(5L, 3L, "alice", "Hi"));
        assertEquals("Comment 3 not found", e.getMessage());
        verify(commentRepository, never()).save(any());
    }

    @Test
    void replyThrowsWhenTheUserOfTheTokenNoLongerExists() {
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video()));
        when(commentRepository.findByIdAndVideoId(3L, 5L)).thenReturn(Optional.of(comment()));
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> commentService.addReply(5L, 3L, "ghost", "Hi"));
        verify(commentRepository, never()).save(any());
    }

    // ===== US-10: likes =====

    private static Comment comment() {
        return new Comment("bob", "Nice", 2, Instant.parse("2020-01-01T00:00:00Z"));
    }

    private User alice;

    private void givenTheCommentAndAlice() {
        alice = new User("alice", "alice@example.com", "hash");
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video()));
        when(commentRepository.findByIdAndVideoId(3L, 5L)).thenReturn(Optional.of(comment()));
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
    }

    @Test
    void likeSavesTheLikeAndIncrementsTheCount() {
        givenTheCommentAndAlice();
        when(commentLikeRepository.existsByCommentIdAndUserId(3L, alice.getId())).thenReturn(false);
        when(commentRepository.findLikeCount(3L)).thenReturn(3);

        CommentLikeResponse response = commentService.likeComment(5L, 3L, "alice");

        ArgumentCaptor<CommentLike> saved = ArgumentCaptor.forClass(CommentLike.class);
        verify(commentLikeRepository).save(saved.capture());
        assertSame(alice, saved.getValue().getUser());
        verify(commentRepository).incrementLikeCount(3L);
        assertEquals(new CommentLikeResponse(3, true), response);
    }

    @Test
    void likingTwiceDoesNotCountTwice() {
        givenTheCommentAndAlice();
        when(commentLikeRepository.existsByCommentIdAndUserId(3L, alice.getId())).thenReturn(true);
        when(commentRepository.findLikeCount(3L)).thenReturn(3);

        CommentLikeResponse response = commentService.likeComment(5L, 3L, "alice");

        verify(commentLikeRepository, never()).save(any());
        verify(commentRepository, never()).incrementLikeCount(any());
        assertEquals(new CommentLikeResponse(3, true), response);
    }

    @Test
    void unlikeRemovesTheLikeAndDecrementsTheCount() {
        givenTheCommentAndAlice();
        when(commentLikeRepository.deleteByCommentIdAndUserId(3L, alice.getId())).thenReturn(1);
        when(commentRepository.findLikeCount(3L)).thenReturn(2);

        CommentLikeResponse response = commentService.unlikeComment(5L, 3L, "alice");

        verify(commentRepository).decrementLikeCount(3L);
        assertEquals(new CommentLikeResponse(2, false), response);
    }

    @Test
    void unlikingACommentNotLikedDoesNotChangeTheCount() {
        givenTheCommentAndAlice();
        when(commentLikeRepository.deleteByCommentIdAndUserId(3L, alice.getId())).thenReturn(0);
        when(commentRepository.findLikeCount(3L)).thenReturn(2);

        CommentLikeResponse response = commentService.unlikeComment(5L, 3L, "alice");

        verify(commentRepository, never()).decrementLikeCount(any());
        assertEquals(new CommentLikeResponse(2, false), response);
    }

    @Test
    void likeThrowsWhenTheVideoDoesNotExist() {
        when(videoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(VideoNotFoundException.class, () -> commentService.likeComment(99L, 3L, "alice"));
        verify(commentLikeRepository, never()).save(any());
    }

    @Test
    void likeThrowsWhenTheCommentIsNotOfTheVideo() {
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video()));
        when(commentRepository.findByIdAndVideoId(3L, 5L)).thenReturn(Optional.empty());

        assertThrows(CommentNotFoundException.class, () -> commentService.likeComment(5L, 3L, "alice"));
        assertThrows(CommentNotFoundException.class, () -> commentService.unlikeComment(5L, 3L, "alice"));
        verify(commentLikeRepository, never()).save(any());
    }

    @Test
    void likeThrowsWhenTheUserOfTheTokenNoLongerExists() {
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video()));
        when(commentRepository.findByIdAndVideoId(3L, 5L)).thenReturn(Optional.of(comment()));
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> commentService.likeComment(5L, 3L, "ghost"));
        assertThrows(InvalidCredentialsException.class, () -> commentService.unlikeComment(5L, 3L, "ghost"));
        verify(commentLikeRepository, never()).save(any());
    }

    // ===== Edit and delete =====

    private final User bob = new User("bob", "bob@example.com", "hash");

    /** Comment 3 of video 5, written by Bob. */
    private Comment givenACommentOfBob() {
        Comment comment = new Comment(bob, "Nice", Instant.parse("2020-01-01T00:00:00Z"));
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video()));
        when(commentRepository.findByIdAndVideoId(3L, 5L)).thenReturn(Optional.of(comment));
        return comment;
    }

    @Test
    void theAuthorEditsTheTrimmedTextOfTheComment() {
        Comment comment = givenACommentOfBob();
        when(commentLikeRepository.findLikedCommentIds(5L, "bob")).thenReturn(Set.of());

        CommentResponse response = commentService.editComment(5L, 3L, "bob", "  Very nice ");

        assertEquals("Very nice", comment.getText());
        assertEquals("Very nice", response.text());
        assertEquals("bob", response.username());
        assertTrue(response.edited());
        assertFalse(response.deleted());
        assertEquals(Instant.parse("2020-01-01T00:00:00Z"), response.publishedAt());
        // Locked before it is read, so a like given meanwhile is not lost
        InOrder order = inOrder(commentRepository);
        order.verify(commentRepository).lockById(3L);
        order.verify(commentRepository).findByIdAndVideoId(3L, 5L);
    }

    @Test
    void savingTheSameTextDoesNotMarkItAsEdited() {
        givenACommentOfBob();
        when(commentLikeRepository.findLikedCommentIds(5L, "bob")).thenReturn(Set.of());

        assertFalse(commentService.editComment(5L, 3L, "bob", " Nice ").edited());
    }

    @Test
    void onlyTheAuthorEditsOrDeletesAComment() {
        Comment comment = givenACommentOfBob();

        CommentAccessDeniedException e = assertThrows(CommentAccessDeniedException.class,
                () -> commentService.editComment(5L, 3L, "alice", "Hacked"));
        assertThrows(CommentAccessDeniedException.class, () -> commentService.deleteComment(5L, 3L, "alice"));

        assertTrue(e.getMessage().startsWith("You can only edit or delete your own comments"));
        assertEquals("Nice", comment.getText());
        verify(commentRepository, never()).deleteByIdIn(any());
        verify(commentLikeRepository, never()).deleteByCommentIdIn(any());
    }

    @Test
    void nobodyIsTheAuthorOfAnImportedCommentEvenWithTheSameName() {
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video()));
        when(commentRepository.findByIdAndVideoId(3L, 5L)).thenReturn(Optional.of(comment()));

        assertThrows(CommentAccessDeniedException.class, () -> commentService.deleteComment(5L, 3L, "bob"));
    }

    @Test
    void aCommentWithoutRepliesIsReallyDeleted() {
        Comment comment = givenACommentOfBob();
        when(commentRepository.existsByParentId(3L)).thenReturn(false);

        commentService.deleteComment(5L, 3L, "bob");

        verify(commentLikeRepository).deleteByCommentIdIn(List.of(3L));
        verify(commentRepository).deleteByIdIn(List.of(3L));
        assertFalse(comment.isDeleted());
    }

    @Test
    void aCommentWithRepliesStaysEmpty() {
        Comment comment = givenACommentOfBob();
        when(commentRepository.existsByParentId(3L)).thenReturn(true);

        commentService.deleteComment(5L, 3L, "bob");

        verify(commentLikeRepository).deleteByCommentIdIn(List.of(3L));
        verify(commentRepository, never()).deleteByIdIn(any());
        assertTrue(comment.isDeleted());
        assertEquals("", comment.getText());
        assertEquals("", comment.getAuthor());
        assertNull(comment.getUser());
        assertEquals(0, comment.getLikeCount());
    }

    /** Reply 4 of Bob to a comment 3 of video 5 that was deleted. */
    private void givenAReplyOfBobToADeletedComment() {
        Comment parent = mock(Comment.class);
        lenient().when(parent.getId()).thenReturn(3L);
        when(parent.isDeleted()).thenReturn(true);
        Comment reply = mock(Comment.class);
        when(reply.getUser()).thenReturn(bob);
        when(reply.getParent()).thenReturn(parent);
        when(videoRepository.findById(5L)).thenReturn(Optional.of(video()));
        when(commentRepository.findThreadId(4L, 5L)).thenReturn(Optional.of(3L));
        when(commentRepository.findByIdAndVideoId(4L, 5L)).thenReturn(Optional.of(reply));
    }

    @Test
    void aDeletedCommentGoesWithItsLastReply() {
        givenAReplyOfBobToADeletedComment();
        when(commentRepository.existsByParentId(anyLong())).thenReturn(false);

        commentService.deleteComment(5L, 4L, "bob");

        // The conversation is locked before its reply, so two requests never wait for each other
        InOrder order = inOrder(commentRepository);
        order.verify(commentRepository).lockById(3L);
        order.verify(commentRepository).lockById(4L);
        order.verify(commentRepository).findByIdAndVideoId(4L, 5L);
        order.verify(commentRepository).deleteByIdIn(List.of(4L));
        order.verify(commentRepository).deleteByIdIn(List.of(3L));
    }

    @Test
    void aDeletedCommentStaysWhileItHasOtherReplies() {
        givenAReplyOfBobToADeletedComment();
        when(commentRepository.existsByParentId(4L)).thenReturn(false);
        when(commentRepository.existsByParentId(3L)).thenReturn(true);

        commentService.deleteComment(5L, 4L, "bob");

        verify(commentRepository).deleteByIdIn(List.of(4L));
        verify(commentRepository, never()).deleteByIdIn(List.of(3L));
    }

    @Test
    void unlikingLocksTheCommentBeforeItsLikes() {
        givenTheCommentAndAlice();

        commentService.unlikeComment(5L, 3L, "alice");

        // Same order as a deletion: otherwise both could wait for each other
        InOrder order = inOrder(commentRepository, commentLikeRepository);
        order.verify(commentRepository).lockById(3L);
        order.verify(commentLikeRepository).deleteByCommentIdAndUserId(3L, alice.getId());
    }

    @Test
    void aDeletedCommentIsNotFound() {
        Comment comment = givenACommentOfBob();
        comment.markDeleted(Instant.now());

        assertThrows(CommentNotFoundException.class, () -> commentService.editComment(5L, 3L, "bob", "Again"));
        assertThrows(CommentNotFoundException.class, () -> commentService.deleteComment(5L, 3L, "bob"));
        assertThrows(CommentNotFoundException.class, () -> commentService.addReply(5L, 3L, "bob", "Hi"));
        assertThrows(CommentNotFoundException.class, () -> commentService.likeComment(5L, 3L, "bob"));
        assertThrows(CommentNotFoundException.class, () -> commentService.unlikeComment(5L, 3L, "bob"));
    }
}
