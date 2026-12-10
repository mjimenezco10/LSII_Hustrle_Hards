package com.tecnocampus.LS2.protube_back.services;

/**
 * What a valid session token (access or refresh) says: the id and username of the user and its token version when it
 * was issued. The token is only accepted while the user with that id still has that username and that version (see
 * {@link com.tecnocampus.LS2.protube_back.domain.User#revokeTokens()}).
 */
public record SessionToken(long userId, String username, long version) {
}
