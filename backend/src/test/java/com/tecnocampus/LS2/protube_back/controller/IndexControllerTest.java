package com.tecnocampus.LS2.protube_back.controller;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Routes of the SPA in the production jar (HH-110): every client-side route of frontend/src/App.tsx is forwarded to
 * index.html, through the real security chain, and the template's POST /logout view is gone. Same properties as the
 * other controller tests, so it reuses their Spring context (and its database connections) instead of starting one.
 */
@SpringBootTest({
        "pro_tube.store.dir=c:",
        "pro_tube.load_initial_data=false"
})
@AutoConfigureMockMvc
class IndexControllerTest {

    @Autowired
    MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"/", "/login", "/settings", "/upload", "/analytics", "/favourites", "/subscriptions",
            "/profile/alice", "/videos/3", "/videos/3/edit"})
    void forwardsTheRoutesOfTheSpaToIndexHtml(String route) throws Exception {
        mockMvc.perform(get(route))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));
    }

    @Test
    void theOldLogoutViewNoLongerExists() throws Exception {
        // The real logout is POST /api/auth/logout (HH-99); Spring's session logout is disabled in SecurityConfig
        mockMvc.perform(post("/logout"))
                .andExpect(status().is(anyOf(is(404), is(405))))
                .andExpect(forwardedUrl(null));
    }
}
