package com.tecnocampus.LS2.protube_back.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tecnocampus.LS2.protube_back.services.GoogleAccount;
import com.tecnocampus.LS2.protube_back.services.GoogleTokenVerifier;
import com.tecnocampus.LS2.protube_back.services.InvalidGoogleTokenException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end checks of the auth endpoints through the real security chain and an in-memory database.
 * Each test runs in a transaction that is rolled back, so tests don't see each other's users.
 */
@SpringBootTest({
        "pro_tube.store.dir=c:",
        "pro_tube.load_initial_data=false"
})
@AutoConfigureMockMvc
@Transactional
class AuthControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    // Google itself is not called in tests
    @MockBean
    GoogleTokenVerifier googleTokenVerifier;

    private String registerBody(String username, String email, String password) {
        return """
                {"username": "%s", "email": "%s", "password": "%s"}
                """.formatted(username, email, password);
    }

    private String loginBody(String username, String password) {
        return """
                {"username": "%s", "password": "%s"}
                """.formatted(username, password);
    }

    private String register(String username, String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(username, email, "password123")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(response);
        return json.get("token").asText();
    }

    @Test
    void registeredUserIsLoggedInWithTheReturnedToken() throws Exception {
        String token = register("alice", "alice@mail.com");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.email").value("alice@mail.com"));
    }

    @Test
    void registerRejectsDuplicateUsername() throws Exception {
        register("alice", "alice@mail.com");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("alice", "other@mail.com", "password123")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.username").value("Username is already taken"));
    }

    @Test
    void registerRejectsDuplicateEmail() throws Exception {
        register("alice", "alice@mail.com");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("bob", "alice@mail.com", "password123")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.email").value("Email is already registered"));
    }

    @Test
    void registerRejectsInvalidEmailAndShortPassword() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("alice", "not-an-email", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").value("Email is not valid"))
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void registerRejectsMalformedBody() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    void loginWithCorrectCredentialsReturnsToken() throws Exception {
        register("alice", "alice@mail.com");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("alice", "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.username").value("alice"));
    }

    @Test
    void loginWithWrongPasswordIsRejected() throws Exception {
        register("alice", "alice@mail.com");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("alice", "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username, email or password"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"alice@mail.com", "ALICE@MAIL.COM", " Alice@Mail.com "})
    void loginAcceptsTheEmailInAnyCase(String email) throws Exception {
        register("alice", "alice@mail.com");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email, "password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.username").value("alice"));
    }

    // The same answer in every case, so nobody can find out which accounts exist
    @ParameterizedTest
    @CsvSource({"alice, wrong-password", "alice@mail.com, wrong-password", "ghost, password123",
            "ghost@mail.com, password123"})
    void everyFailedLoginGetsTheSameAnswer(String usernameOrEmail, String password) throws Exception {
        register("alice", "alice@mail.com");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(usernameOrEmail, password)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username, email or password"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void loginWithoutUsernameOrEmailIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(" ", "password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.username").value("Username or email is required"));
    }

    @Test
    void meWithoutTokenIsRejected() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meWithInvalidTokenIsRejected() throws Exception {
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void videosStayPublic() throws Exception {
        mockMvc.perform(get("/api/videos"))
                .andExpect(status().isOk());
    }

    @Test
    void unknownApiEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/not-configured"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void corsAllowsConfiguredLocalFrontendOrigin() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }

    @Test
    void corsRejectsUnconfiguredOrigin() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://untrusted.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    private String googleBody(String credential) {
        return """
                {"credential": "%s"}
                """.formatted(credential);
    }

    // Its random password is unknown: the answer does not reveal that the account exists or that it uses Google
    @Test
    void aGoogleAccountWithoutPasswordCannotLogInWithItsEmail() throws Exception {
        when(googleTokenVerifier.verify("google-token")).thenReturn(new GoogleAccount("g-carol", "carol@gmail.com", "Carol"));
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(googleBody("google-token")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("carol@gmail.com", "password123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username, email or password"));
    }

    @Test
    void googleLoginCreatesAccountAndReturnsUsableToken() throws Exception {
        when(googleTokenVerifier.verify("google-token")).thenReturn(new GoogleAccount("g-carol", "carol@gmail.com", "Carol"));

        String response = mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(googleBody("google-token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value("carol"))
                .andExpect(jsonPath("$.user.email").value("carol@gmail.com"))
                .andExpect(jsonPath("$.user.hasPassword").value(false))
                .andExpect(jsonPath("$.user.googleLinked").value(true))
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(response).get("token").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("carol"));
    }

    @Test
    void googleLoginReusesAccountWithSameEmail() throws Exception {
        register("alice", "alice@mail.com");
        when(googleTokenVerifier.verify("google-token")).thenReturn(new GoogleAccount("g-alice", "alice@mail.com", "Alice"));

        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(googleBody("google-token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value("alice"))
                .andExpect(jsonPath("$.user.hasPassword").value(true))
                .andExpect(jsonPath("$.user.googleLinked").value(true));

        // Still one account: registering the email again is rejected
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("alice2", "alice@mail.com", "password123")))
                .andExpect(status().isConflict());
    }

    @Test
    void registerRejectsEmailOfAnAccountCreatedWithGoogle() throws Exception {
        when(googleTokenVerifier.verify("google-token")).thenReturn(new GoogleAccount("g-carol", "carol@gmail.com", "Carol"));
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(googleBody("google-token")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("other", "Carol@Gmail.com", "password123")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.email").value("Email is already registered"));
    }

    @Test
    void googleLoginWithInvalidCredentialIsRejected() throws Exception {
        when(googleTokenVerifier.verify("bad")).thenThrow(
                new InvalidGoogleTokenException("error.google.invalid", "Invalid Google credential"));

        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(googleBody("bad")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid Google credential"));
    }

    @Test
    void googleLoginWithoutCredentialIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(googleBody("")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.credential").value("Google credential is required"));
    }

    private String refreshTokenOf(String username, String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(username, email, "password123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("refreshToken").asText();
    }

    private String refreshBody(String refreshToken) {
        return """
                {"refreshToken": "%s"}
                """.formatted(refreshToken);
    }

    @Test
    void refreshGivesANewSessionThatWorks() throws Exception {
        String refreshToken = refreshTokenOf("alice", "alice@mail.com");

        String response = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(refreshToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value("alice"))
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(response).get("token").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"));
    }

    @Test
    void refreshRejectsAnAccessToken() throws Exception {
        String accessToken = register("alice", "alice@mail.com");

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(accessToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshRejectsAnInvalidToken() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody("not-a-jwt")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshRequiresAToken() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refreshTokenIsNotAcceptedForRequests() throws Exception {
        String refreshToken = refreshTokenOf("alice", "alice@mail.com");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());
    }

    private JsonNode sessionOf(String username, String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(username, email, "password123")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    @Test
    void logoutRevokesTheAccessAndRefreshTokens() throws Exception {
        JsonNode session = sessionOf("alice", "alice@mail.com");
        String token = session.get("token").asText();
        String refreshToken = session.get("refreshToken").asText();

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refreshBody(refreshToken)))
                .andExpect(status().isUnauthorized());
        // A revoked token cannot log out again either
        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutKeepsTheAccountUsableWithANewLogin() throws Exception {
        String oldToken = register("alice", "alice@mail.com");
        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isNoContent());

        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("alice", "password123")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newToken = objectMapper.readTree(response).get("token").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());
    }

    @Test
    void logoutRequiresAToken() throws Exception {
        mockMvc.perform(post("/api/auth/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void revokedTokenStillBrowsesThePublicRoutesAsAVisitor() throws Exception {
        String token = register("alice", "alice@mail.com");
        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/videos").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void googleConfigReturnsTheClientIdOfTheBackend() throws Exception {
        when(googleTokenVerifier.getClientId()).thenReturn("client-id.apps.googleusercontent.com");

        mockMvc.perform(get("/api/auth/google/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value("client-id.apps.googleusercontent.com"));
    }
}
