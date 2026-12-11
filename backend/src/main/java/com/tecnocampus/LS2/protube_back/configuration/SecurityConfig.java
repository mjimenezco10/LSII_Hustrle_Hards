package com.tecnocampus.LS2.protube_back.configuration;

import com.tecnocampus.LS2.protube_back.services.SessionService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SessionService sessionService) throws Exception {
        http
                // Stateless REST API authenticated with a JWT header: no cookies, so no CSRF protection needed
                .csrf(AbstractHttpConfigurer::disable)
                // Reuses the CORS mappings defined in MvcConfig
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                // Spring's session logout does not apply to JWTs: POST /api/auth/logout (AuthController) revokes the
                // tokens of the user instead, and the frontend then discards them
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        // Documentation: the OpenAPI description and Swagger UI are public
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
                        .permitAll()
                        // Public authentication flows; all other API routes require a valid session by default
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login",
                                "/api/auth/google", "/api/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/google/config").permitAll()
                        // Public video browsing and rating summaries
                        .requestMatchers(HttpMethod.GET, "/api/videos", "/api/videos/*",
                                "/api/videos/*/rating").permitAll()
                        // Public profiles and channel subscriber counts
                        .requestMatchers(HttpMethod.GET, "/api/profiles/**", "/api/subscriptions/channel").permitAll()
                        // HEAD is the HTTP equivalent of GET for these public resources
                        .requestMatchers(HttpMethod.HEAD, "/api/videos", "/api/videos/*", "/api/videos/*/rating",
                                "/api/profiles/**", "/api/subscriptions/channel").permitAll()
                        // Anyone may record a view; the service associates authenticated viewers when available
                        .requestMatchers(HttpMethod.POST, "/api/videos/*/views").permitAll()
                        // Fail closed for current and future API endpoints unless explicitly made public above
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .addFilterBefore(new JwtAuthenticationFilter(sessionService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
