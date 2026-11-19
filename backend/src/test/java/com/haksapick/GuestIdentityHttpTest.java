package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:sqlite:build/test-guest-http.db")
class GuestIdentityHttpTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder encoder;
    private final HttpClient client = HttpClient.newHttpClient();
    @Test void bootstrapsAndUsesBearerThroughActualTomcatWhileCookieAloneFails() throws Exception {
        var bootstrap = send("/dev/guest-sessions", "POST", null, null);
        assertEquals(200, bootstrap.statusCode());
        String cookie = bootstrap.headers().firstValue("set-cookie").orElseThrow().split(";", 2)[0];
        String token = json.readTree(bootstrap.body()).get("data").get("accessToken").asText();
        assertEquals(401, send("/me/notifications", "GET", cookie, null).statusCode());
        assertEquals(200, send("/me/notifications", "GET", null, token).statusCode());
        assertEquals(200, send("/me/notifications/by-notice/read?noticeId=notice-1", "PATCH", null, token).statusCode());
    }
    @Test void encodedAndMatrixPathsCannotBypassAuthentication() throws Exception {
        for (String path : List.of("/internal/recommendations/notifications", "/internal;ignored/recommendations/notifications", "/%69nternal/recommendations/notifications")) {
            int status = send(path, "POST", null, null).statusCode();
            assertTrue(status == 400 || status == 401, path + " returned " + status);
        }
        for (String path : List.of("/me;ignored", "/%6de")) {
            var response = send(path, "GET", null, null);
            assertTrue(response.statusCode() == 400 || response.statusCode() == 401);
            assertTrue(json.readTree(response.body()).get("payload").has("code"));
        }
    }
    @Test void actualEventStreamCompletesAtBearerExpiry() throws Exception {
        String token = TestTokens.token(encoder, "expiring-stream-user", "", "urn:haksapick:local-dev", "haksapick", java.time.Instant.now().plusSeconds(2));
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/tools/haksapick/me/notifications/events"))
            .header("Authorization", "Bearer " + token).timeout(Duration.ofSeconds(5)).GET().build();
        long started = System.nanoTime();
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/event-stream"));
        try (var input = response.body()) {
            String body = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try { return new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
                catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
            }).get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue(body.contains("event:connected"));
            assertFalse(body.contains("payload"));
        }
        assertTrue(Duration.ofNanos(System.nanoTime() - started).toMillis() < 5_000);
        var rejected = send("/me/notifications/events", "GET", null, token);
        assertEquals(401, rejected.statusCode());
        assertEquals("UNAUTHORIZED", json.readTree(rejected.body()).get("payload").get("code").asText());
    }
    private HttpResponse<String> send(String path, String method, String cookie, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/tools/haksapick" + path)).timeout(Duration.ofSeconds(5));
        if (cookie != null) request.header("Cookie", cookie);
        if (token != null) request.header("Authorization", "Bearer " + token);
        request.method(method, HttpRequest.BodyPublishers.noBody());
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
