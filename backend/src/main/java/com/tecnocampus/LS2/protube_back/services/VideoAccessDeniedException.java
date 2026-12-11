package com.tecnocampus.LS2.protube_back.services;

/**
 * Thrown when a user tries to change or delete a video they did not upload (US-07). Mapped to 403 by
 * ApiExceptionHandler.
 */
public class VideoAccessDeniedException extends LocalizedException {

    public VideoAccessDeniedException(Long id) {
        this("error.video.accessDenied", "You can only edit your own videos (video " + id + ")", id);
    }

    private VideoAccessDeniedException(String messageKey, String message, Long id) {
        super(messageKey, message, String.valueOf(id));
    }

    /**
     * Same error with the text of a deletion.
     */
    public static VideoAccessDeniedException onDelete(Long id) {
        return new VideoAccessDeniedException("error.video.deleteDenied",
                "You can only delete your own videos (video " + id + ")", id);
    }
}
