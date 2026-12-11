package com.tecnocampus.LS2.protube_back.configuration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The app served by nginx (Docker on localhost:8080, a Cloudflare tunnel on https) calls the API on its own origin.
 * The browser still sends an Origin header, which CORS must accept as the same origin even though it is not in
 * {@code pro_tube.cors.allowed-origins}. Runs on a real Tomcat, which applies the X-Forwarded-* headers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "pro_tube.store.dir=c:",
        "pro_tube.load_initial_data=false"
})
class SameOriginBehindProxyTest {

    private static final String API = "/api/auth/google/config";

    @LocalServerPort
    int port;

    private final HttpClient client = HttpClient.newHttpClient();

    /** A request with the headers nginx adds (frontend/docker/nginx.conf). */
    private int get(String origin, String forwardedProto, int forwardedPort) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + API))
                .header("Origin", origin)
                .header("X-Forwarded-Proto", forwardedProto)
                .header("X-Forwarded-Port", String.valueOf(forwardedPort))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void aPageOnTheSameHostAndPortCallsTheApi() throws Exception {
        // Docker: the page is on http://localhost:8080 and nginx forwards that port
        assertThat(get("http://localhost:" + port, "http", port)).isEqualTo(200);
    }

    @Test
    void aPageServedOnHttpsByATunnelCallsTheApi() throws Exception {
        // The tunnel ends HTTPS: nginx keeps its X-Forwarded-Proto and the default port 443
        assertThat(get("https://localhost", "https", 443)).isEqualTo(200);
    }

    @Test
    void anotherSiteIsStillRejected() throws Exception {
        assertThat(get("https://evil.example", "http", port)).isEqualTo(403);
    }
}
