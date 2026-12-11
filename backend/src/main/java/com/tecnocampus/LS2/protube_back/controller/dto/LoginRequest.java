package com.tecnocampus.LS2.protube_back.controller.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * {@code username} is the username or the email of the account: it keeps its name so the clients written when only the
 * username was accepted still work.
 */
public record LoginRequest(
        @NotBlank(message = "{validation.usernameOrEmail.required}")
        String username,

        @NotBlank(message = "{validation.password.required}")
        String password
) {
}
