package com.tecnocampus.LS2.protube_back.configuration;

import com.tecnocampus.LS2.protube_back.services.SessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock
    SessionService sessionService;

    @Mock
    FilterChain chain;

    final MockHttpServletRequest request = new MockHttpServletRequest();
    final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void filter() throws ServletException, IOException {
        new JwtAuthenticationFilter(sessionService).doFilter(request, response, chain);
    }

    @Test
    void authenticatesTheUserOfAValidToken() throws Exception {
        request.addHeader("Authorization", "Bearer valid");
        when(sessionService.authenticate("valid")).thenReturn(Optional.of("alice"));

        filter();

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertEquals("alice", authentication.getName());
        verify(chain).doFilter(request, response);
    }

    @Test
    void leavesTheRequestAnonymousWhenTheTokenIsRevoked() throws Exception {
        request.addHeader("Authorization", "Bearer revoked");
        when(sessionService.authenticate("revoked")).thenReturn(Optional.empty());

        filter();

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }

    @Test
    void ignoresRequestsWithoutABearerToken() throws Exception {
        request.addHeader("Authorization", "Basic abc");

        filter();

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(sessionService, never()).authenticate(any());
        verify(chain).doFilter(request, response);
    }
}
