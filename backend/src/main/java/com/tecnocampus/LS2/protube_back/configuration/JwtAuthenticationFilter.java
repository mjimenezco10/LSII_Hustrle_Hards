package com.tecnocampus.LS2.protube_back.configuration;

import com.tecnocampus.LS2.protube_back.services.SessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Reads the "Authorization: Bearer <token>" header of each request and, if the token is valid and not revoked (see
 * {@link SessionService}), marks the request as authenticated with the username stored in it. Otherwise the request
 * goes on as anonymous: public routes still answer and private ones answer 401 (see {@link SecurityConfig}).
 * <p>
 * Not a @Component on purpose: Spring Boot would also register it as a plain servlet filter and it
 * would run outside the security chain. It is created in {@link SecurityConfig} instead.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final SessionService sessionService;

    public JwtAuthenticationFilter(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (header != null && header.startsWith(BEARER_PREFIX)) {
            sessionService.authenticate(header.substring(BEARER_PREFIX.length()))
                    .ifPresent(username -> SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(username, null, List.of())));
        }

        chain.doFilter(request, response);
    }
}
