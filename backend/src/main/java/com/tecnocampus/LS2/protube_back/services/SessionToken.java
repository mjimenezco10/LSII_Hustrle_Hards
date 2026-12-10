package com.tecnocampus.LS2.protube_back.services;

/**
 * What a valid session token (access or refresh) says: the user and the token version of that user when it was
 * issued. The token is only accepted while that version is still the current one of the user (see
 * {@link com.tecnocampus.LS2.protube_back.domain.User#revokeTokens()}).
 */
public record SessionToken(String username, long version) {
}
