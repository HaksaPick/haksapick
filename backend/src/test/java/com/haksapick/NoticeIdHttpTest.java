package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:sqlite:build/test-notice-id-http.db"
})
class NoticeIdHttpTest {

    @LocalServerPort
    private int port;

    @Autowired
    private NotificationRepository repository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder jwtEncoder;

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @BeforeEach
    @AfterEach
    void clearData() {
        repository.deleteAll();
    }

    @Test
    void readsReservedAndDotSegmentNoticeIdsThroughActualTomcat() throws Exception {
        for (String noticeId : List.of("board/notice #1?x=1%2F", "..")) {
            UUID first = create("student-1", noticeId, "v1");
            UUID second = create("student-1", noticeId, "v2");
            UUID otherUser = create("student-2", noticeId, "v1");
            String query = URLEncoder.encode(noticeId, StandardCharsets.UTF_8);
            String path = "/me/notifications/by-notice/read?noticeId=" + query + "&userId=student-2";
            HttpResponse<String> read = patch(path);
            assertEquals(200, read.statusCode());
            assertEquals(2, objectMapper.readTree(read.body()).get("data").get("updatedCount").asInt());
            var readAt = repository.findById(first).orElseThrow().getReadAt();
            assertTrue(readAt != null);
            assertEquals(readAt, repository.findById(second).orElseThrow().getReadAt());
            assertNull(repository.findById(otherUser).orElseThrow().getReadAt());
            HttpResponse<String> repeated = patch(path);
            assertEquals(200, repeated.statusCode());
            assertEquals(0, objectMapper.readTree(repeated.body()).get("data").get("updatedCount").asInt());
        }
    }

    @Test
    void rejectsMissingBlankAndOversizedNoticeIds() throws Exception {
        for (String query : List.of("", "?noticeId=+", "?noticeId=" + "x".repeat(256))) {
            assertEquals(400, patch("/me/notifications/by-notice/read" + query).statusCode());
        }
        assertEquals(0, repository.count());
    }

    private UUID create(String userId, String noticeId, String version) throws Exception {
        String json = objectMapper.writeValueAsString(Map.of(
                "user_id", userId, "notice_id", noticeId,
                "content_version", version, "notify_candidate", true));
        HttpRequest request = HttpRequest.newBuilder(uri("/internal/recommendations/notifications"))
                .header("Authorization", "Bearer " + TestTokens.token(jwtEncoder, "student-1", "notice:notify"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).timeout(Duration.ofSeconds(5)).build();
        HttpResponse<String> result = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(201, result.statusCode());
        return UUID.fromString(objectMapper.readTree(result.body()).get("data").get("notificationId").asText());
    }

    private HttpResponse<String> patch(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Authorization", "Bearer " + TestTokens.token(jwtEncoder, "student-1", ""))
                .method("PATCH", HttpRequest.BodyPublishers.noBody()).timeout(Duration.ofSeconds(5)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + "/api/tools/haksapick" + path);
    }
}
