package com.tecnocampus.LS2.protube_back.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Text of a comment: body of the requests to comment on a video (US-09), reply to a comment (US-10) and edit a comment.
 */
public record CreateCommentRequest(
        @NotBlank(message = "{validation.comment.required}")
        @Size(max = CreateCommentRequest.MAX_LENGTH,
                message = "{validation.comment.size}")
        String text) {

    public static final int MAX_LENGTH = 1000;
}
