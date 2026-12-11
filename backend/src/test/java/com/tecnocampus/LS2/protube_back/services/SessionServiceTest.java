package com.tecnocampus.LS2.protube_back.services;

import com.tecnocampus.LS2.protube_back.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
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
        when(jwtService.readAccessToken("token")).thenReturn(Optional.of(new SessionToken(1, "alice", 2)));
        when(userRepository.findTokenVersion(1, "alice")).thenReturn(Optional.of(2L));

        assertEquals(Optional.of("alice"), sessionService.authenticate("token"));
    }

    @Test
    void rejectsATokenRevokedByALogoutOrAPasswordChange() {
        when(jwtService.readAccessToken("old-token")).thenReturn(Optional.of(new SessionToken(1, "alice", 1)));
        when(userRepository.findTokenVersion(1, "alice")).thenReturn(Optional.of(2L));

        assertTrue(sessionService.authenticate("old-token").isEmpty());
    }

    @Test
    void rejectsATokenWhoseUserNoLongerExists() {
        when(jwtService.readAccessToken("token")).thenReturn(Optional.of(new SessionToken(9, "ghost", 0)));
        when(userRepository.findTokenVersion(9, "ghost")).thenReturn(Optional.empty());

        assertTrue(sessionService.authenticate("token").isEmpty());
    }

    @Test
    void rejectsTheTokenOfADeletedOrRenamedUserEvenIfAnotherAccountHasTheUsername() {
        // Account 1 was "alice"; account 2 is "alice" now, with the same token version as the old token
        when(jwtService.readAccessToken("old-token")).thenReturn(Optional.of(new SessionToken(1, "alice", 0)));
        when(userRepository.findTokenVersion(1, "alice")).thenReturn(Optional.empty());

        assertTrue(sessionService.authenticate("old-token").isEmpty());
        verify(userRepository, never()).findByUsername(any());
    }

    @Test
    void rejectsAnInvalidTokenWithoutReadingTheDatabase() {
        when(jwtService.readAccessToken("bad")).thenReturn(Optional.empty());

        assertTrue(sessionService.authenticate("bad").isEmpty());
        verify(userRepository, never()).findTokenVersion(anyLong(), any());
    }

    @Test
    void revokeTokensIncrementsAtomicallyAndReturnsTheVersionReadAfterwards() {
        when(userRepository.incrementTokenVersion(1)).thenReturn(1);
        // 3, not 1: two revocations of other devices committed before this one
        when(userRepository.findTokenVersionById(1)).thenReturn(Optional.of(3L));

        assertEquals(3, sessionService.revokeTokens(1));

        InOrder order = inOrder(userRepository);
        order.verify(userRepository).incrementTokenVersion(1);
        order.verify(userRepository).findTokenVersionById(1);
    }

    @Test
    void revokeTokensFailsWhenTheUserNoLongerExists() {
        when(userRepository.incrementTokenVersion(9)).thenReturn(0);

        assertThrows(InvalidCredentialsException.class, () -> sessionService.revokeTokens(9));
        verify(userRepository, never()).findTokenVersionById(anyLong());
    }

    @Test
    void revokeTokensFailsIfTheVersionCannotBeReadAgain() {
        when(userRepository.incrementTokenVersion(1)).thenReturn(1);
        when(userRepository.findTokenVersionById(1)).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> sessionService.revokeTokens(1));
    }
}
