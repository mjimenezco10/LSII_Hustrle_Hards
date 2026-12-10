package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock
    JwtService jwtService;

    @Mock
    UserRepository userRepository;

    @InjectMocks
    SessionService sessionService;

    @Test
    void acceptsATokenWithTheCurrentVersion() {
        when(jwtService.readAccessToken("token")).thenReturn(Optional.of(new SessionToken("alice", 2)));
        when(userRepository.findTokenVersionByUsername("alice")).thenReturn(Optional.of(2L));

        assertEquals(Optional.of("alice"), sessionService.authenticate("token"));
    }

    @Test
    void rejectsATokenRevokedByALogoutOrAPasswordChange() {
        when(jwtService.readAccessToken("old-token")).thenReturn(Optional.of(new SessionToken("alice", 1)));
        when(userRepository.findTokenVersionByUsername("alice")).thenReturn(Optional.of(2L));

        assertTrue(sessionService.authenticate("old-token").isEmpty());
    }

    @Test
    void rejectsATokenWhoseUserNoLongerExists() {
        when(jwtService.readAccessToken("token")).thenReturn(Optional.of(new SessionToken("ghost", 0)));
        when(userRepository.findTokenVersionByUsername("ghost")).thenReturn(Optional.empty());

        assertTrue(sessionService.authenticate("token").isEmpty());
    }

    @Test
    void rejectsAnInvalidTokenWithoutReadingTheDatabase() {
        when(jwtService.readAccessToken("bad")).thenReturn(Optional.empty());

        assertTrue(sessionService.authenticate("bad").isEmpty());
        verify(userRepository, never()).findTokenVersionByUsername(any());
    }
}
