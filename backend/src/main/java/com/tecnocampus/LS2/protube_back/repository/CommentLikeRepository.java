package com.tecnocampus.LS2.protube_back.repository;

import com.tecnocampus.LS2.protube_back.domain.CommentLike;
import com.tecnocampus.LS2.protube_back.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Set;

public interface CommentLikeRepository extends JpaRepository<CommentLike, Long> {

    boolean existsByCommentIdAndUserId(Long commentId, Long userId);

    // Returns how many rows were deleted (0 if the user did not like the comment)
    @Modifying
    @Query("DELETE FROM CommentLike l WHERE l.comment.id = :commentId AND l.user.id = :userId")
    int deleteByCommentIdAndUserId(@Param("commentId") Long commentId, @Param("userId") Long userId);

    /**
     * Ids of the comments of a video liked by a user, to tell the frontend which like buttons are pressed.
     */
    @Query("SELECT l.comment.id FROM CommentLike l WHERE l.comment.video.id = :videoId AND l.user.username = :username")
    Set<Long> findLikedCommentIds(@Param("videoId") Long videoId, @Param("username") String username);

    // Deleting an account: its likes and the likes of the comments deleted with it
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM CommentLike l WHERE l.user = :user")
    int deleteByUser(@Param("user") User user);

    @Modifying
    @Query("DELETE FROM CommentLike l WHERE l.comment.id IN :commentIds")
    int deleteByCommentIdIn(@Param("commentIds") Collection<Long> commentIds);

    // Deleting a video: the likes of its comments
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM CommentLike l WHERE l.comment IN (SELECT c FROM Comment c WHERE c.video.id = :videoId)")
    int deleteAllOfVideo(@Param("videoId") Long videoId);
}
