package com.tecnocampus.LS2.protube_back.controller;

import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import com.tecnocampus.LS2.protube_back.services.JwtService;

/**
 * Access tokens for the endpoint tests: a token identifies its user by id, so it is built from the saved user.
 */
final class TestSessions {

    // No saved user gets this id: a token with it behaves like the token of a deleted account
    static final long UNKNOWN_USER_ID = Long.MAX_VALUE;

    private TestSessions() {
    }

    /**
     * @return a valid access token of the saved user with this username, or, if there is none, a token whose user
     * does not exist
     */
    static String accessToken(JwtService jwtService, UserRepository userRepository, String username) {
        return userRepository.findByUsername(username)
                .map(user -> jwtService.generateToken(user.getId(), user.getUsername(), user.getTokenVersion()))
                .orElseGet(() -> jwtService.generateToken(UNKNOWN_USER_ID, username, 0));
    }
}
