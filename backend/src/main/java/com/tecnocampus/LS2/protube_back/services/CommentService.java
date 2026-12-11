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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class CommentService {

    private final VideoRepository videoRepository;
    private final UserRepository userRepository;
    private final CommentRepository commentRepository;
    private final CommentLikeRepository commentLikeRepository;

    public CommentService(VideoRepository videoRepository, UserRepository userRepository,
                          CommentRepository commentRepository, CommentLikeRepository commentLikeRepository) {
        this.videoRepository = videoRepository;
        this.userRepository = userRepository;
        this.commentRepository = commentRepository;
        this.commentLikeRepository = commentLikeRepository;
    }

    /**
     * US-09: publishes a comment of {@code username} on a video, dated now and without likes.
     *
     * @throws VideoNotFoundException      if the video does not exist
     * @throws InvalidCredentialsException if the user of the token no longer exists
     */
    @Transactional
    public CommentResponse addComment(Long videoId, String username, String text) {
        Video video = findVideo(videoId);
        User author = findUser(username);

        Comment comment = new Comment(author, text.trim(), Instant.now());
        // Links both sides of the relation, so the video shows it if it is read again in this transaction
        video.addComment(comment);
        return CommentResponse.from(commentRepository.save(comment));
    }

    /**
     * US-10: publishes a reply of {@code username} to a comment of a video. There is only one level of replies, so
     * a reply to a reply is attached to the top-level comment of the conversation.
     *
     * @throws VideoNotFoundException      if the video does not exist
     * @throws CommentNotFoundException    if the comment does not exist, belongs to another video or was deleted
     * @throws InvalidCredentialsException if the user of the token no longer exists
     */
    @Transactional
    public CommentResponse addReply(Long videoId, Long commentId, String username, String text) {
        Video video = findVideo(videoId);
        Comment comment = lockComment(videoId, commentId);
        User author = findUser(username);

        Comment parent = comment.getParent() != null ? comment.getParent() : comment;
        if (parent.isDeleted()) {
            throw new CommentNotFoundException(commentId);
        }
        Comment reply = new Comment(author, text.trim(), Instant.now());
        // A reply also belongs to the video, so it is saved and deleted with it like any other comment
        video.addComment(reply);
        parent.addReply(reply);
        return CommentResponse.from(commentRepository.save(reply));
    }

    /**
     * US-10: {@code username} likes a comment. Liking it again changes nothing.
     *
     * @throws VideoNotFoundException      if the video does not exist
     * @throws CommentNotFoundException    if the comment does not exist, belongs to another video or was deleted
     * @throws InvalidCredentialsException if the user of the token no longer exists
     */
    @Transactional
    public CommentLikeResponse likeComment(Long videoId, Long commentId, String username) {
        findVideo(videoId);
        Comment comment = lockComment(videoId, commentId);
        User user = findUser(username);

        if (!commentLikeRepository.existsByCommentIdAndUserId(commentId, user.getId())) {
            commentLikeRepository.save(new CommentLike(comment, user));
            commentRepository.incrementLikeCount(commentId);
        }
        return new CommentLikeResponse(commentRepository.findLikeCount(commentId), true);
    }

    /**
     * US-10: {@code username} stops liking a comment. Unliking a comment that was not liked changes nothing.
     *
     * @throws VideoNotFoundException      if the video does not exist
     * @throws CommentNotFoundException    if the comment does not exist, belongs to another video or was deleted
     * @throws InvalidCredentialsException if the user of the token no longer exists
     */
    @Transactional
    public CommentLikeResponse unlikeComment(Long videoId, Long commentId, String username) {
        findVideo(videoId);
        lockComment(videoId, commentId);
        User user = findUser(username);

        // Only a like that really existed lowers the count
        if (commentLikeRepository.deleteByCommentIdAndUserId(commentId, user.getId()) > 0) {
            commentRepository.decrementLikeCount(commentId);
        }
        return new CommentLikeResponse(commentRepository.findLikeCount(commentId), false);
    }

    /**
     * Changes the text of a comment or reply written by {@code username} and marks it as edited. Saving the same text
     * changes nothing.
     *
     * @throws VideoNotFoundException       if the video does not exist
     * @throws CommentNotFoundException     if the comment does not exist, belongs to another video or was deleted
     * @throws CommentAccessDeniedException if {@code username} did not write it
     */
    @Transactional
    public CommentResponse editComment(Long videoId, Long commentId, String username, String text) {
        findVideo(videoId);
        Comment comment = lockComment(videoId, commentId);
        checkAuthor(comment, username);

        String newText = text.trim();
        if (!newText.equals(comment.getText())) {
            comment.edit(newText, Instant.now());
        }
        return CommentResponse.from(comment, commentLikeRepository.findLikedCommentIds(videoId, username));
    }

    /**
     * Deletes a comment or reply written by {@code username}, with its likes. A comment with replies stays as
     * "[deleted]", without its text nor its author, so the replies of other users are not lost; it goes with its last
     * reply.
     *
     * @throws VideoNotFoundException       if the video does not exist
     * @throws CommentNotFoundException     if the comment does not exist, belongs to another video or was deleted
     * @throws CommentAccessDeniedException if {@code username} did not write it
     */
    @Transactional
    public void deleteComment(Long videoId, Long commentId, String username) {
        findVideo(videoId);
        Comment comment = lockComment(videoId, commentId);
        checkAuthor(comment, username);

        commentLikeRepository.deleteByCommentIdIn(List.of(commentId));
        if (commentRepository.existsByParentId(commentId)) {
            comment.markDeleted(Instant.now());
            return;
        }
        commentRepository.deleteByIdIn(List.of(commentId));
        Comment parent = comment.getParent();
        if (parent != null && parent.isDeleted() && !commentRepository.existsByParentId(parent.getId())) {
            commentRepository.deleteByIdIn(List.of(parent.getId()));
        }
    }

    // Comments imported from the store have no account, so nobody is their author, even with the same name
    private static void checkAuthor(Comment comment, String username) {
        if (comment.getUser() == null || !comment.getUser().getUsername().equals(username)) {
            throw new CommentAccessDeniedException(comment.getId());
        }
    }

    /**
     * Reads a comment that is going to change, once no other request is changing its conversation. The top-level
     * comment is always locked first, so two requests never wait for each other.
     */
    private Comment lockComment(Long videoId, Long commentId) {
        Long threadId = commentRepository.findThreadId(commentId, videoId)
                .orElseThrow(() -> new CommentNotFoundException(commentId));
        commentRepository.lockById(threadId);
        if (!threadId.equals(commentId)) {
            commentRepository.lockById(commentId);
        }
        // Read after the lock, to see what the other requests changed
        return findComment(videoId, commentId);
    }

    private Video findVideo(Long videoId) {
        return videoRepository.findById(videoId).orElseThrow(() -> new VideoNotFoundException(videoId));
    }

    private Comment findComment(Long videoId, Long commentId) {
        return commentRepository.findByIdAndVideoId(commentId, videoId)
                .filter(comment -> !comment.isDeleted())
                .orElseThrow(() -> new CommentNotFoundException(commentId));
    }

    private User findUser(String username) {
        return userRepository.findByUsername(username).orElseThrow(InvalidCredentialsException::new);
    }
}
