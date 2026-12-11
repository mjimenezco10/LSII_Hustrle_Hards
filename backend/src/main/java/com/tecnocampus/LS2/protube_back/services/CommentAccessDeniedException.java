package com.tecnocampus.LS2.protube_back.services;

/**
 * Thrown when a user tries to edit or delete a comment they did not write. Mapped to 403 by ApiExceptionHandler.
 */
public class CommentAccessDeniedException extends LocalizedException {

    public CommentAccessDeniedException(Long id) {
        super("error.comment.accessDenied", "You can only edit or delete your own comments (comment " + id + ")",
                String.valueOf(id));
    }
}
