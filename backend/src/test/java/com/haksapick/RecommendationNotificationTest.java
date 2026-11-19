package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletException;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:build/test-notification-ingest.db"
})
@AutoConfigureMockMvc
class RecommendationNotificationTest {
    @Autowired org.springframework.web.context.WebApplicationContext webContext;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder jwtEncoder;
    @org.junit.jupiter.api.BeforeEach
    void authenticateRequests() {
        mockMvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(webContext)
            .addFilters(webContext.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class))
            .defaultRequest(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/")
                .header("Authorization", "Bearer " + TestTokens.token(jwtEncoder, "student-1", "notice:notify"))).build();
    }


    private static final String PATH = "/api/tools/haksapick/internal/recommendations/notifications";
    private static final String CANDIDATE = """
            {"user_id":"student-1","notice_id":"notice-1",
             "content_version":"v1","notify_candidate":true}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationRepository repository;

    @Autowired
    private NotificationService service;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void clearTestData() {
        repository.deleteAll();
    }

    @Test
    void createsUnreadNotificationWithServerGeneratedIdAndTime() throws Exception {
        Instant before = Instant.now().minusMillis(1);
        MvcResult response = send(CANDIDATE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("CREATED"))
                .andExpect(jsonPath("$.data.notificationId").isString())
                .andReturn();

        UUID id = notificationId(response);
        Notification saved = repository.findById(id).orElseThrow();
        assertEquals("student-1", saved.getUserId());
        assertEquals("notice-1", saved.getNoticeId());
        assertEquals("v1", saved.getNoticeVersion());
        assertNull(saved.getReadAt());
        assertNotNull(saved.getCreatedAt());
        assertTrue(!saved.getCreatedAt().isBefore(before));
        assertTrue(!saved.getCreatedAt().isAfter(Instant.now()));
        assertEquals(1, service.getUnreadCount("student-1"));
    }

    @Test
    void repeatedRecommendationKeepsOriginalIdCreationTimeAndReadState() throws Exception {
        UUID firstId = notificationId(send(CANDIDATE).andExpect(status().isCreated()).andReturn());
        Notification first = service.markRead("student-1", firstId).orElseThrow();

        MvcResult repeated = send(CANDIDATE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DUPLICATE"))
                .andReturn();

        assertEquals(firstId, notificationId(repeated));
        Notification saved = repository.findById(firstId).orElseThrow();
        assertEquals(first.getCreatedAt(), saved.getCreatedAt());
        assertEquals(first.getReadAt(), saved.getReadAt());
        assertEquals(1, repository.count());
        assertEquals(0, service.getUnreadCount("student-1"));
    }

    @Test
    void newNoticeVersionAndAnotherUserEachGetTheirOwnNotification() throws Exception {
        UUID originalId = notificationId(send(CANDIDATE).andExpect(status().isCreated()).andReturn());
        Instant originalReadAt = service.markRead("student-1", originalId).orElseThrow().getReadAt();
        UUID newVersionId = notificationId(send(CANDIDATE.replace("v1", "v2"))
                .andExpect(status().isCreated()).andReturn());
        UUID otherUserId = notificationId(send(CANDIDATE.replace("student-1", "student-2"))
                .andExpect(status().isCreated()).andReturn());

        assertTrue(!originalId.equals(newVersionId) && !originalId.equals(otherUserId));
        assertNull(repository.findById(newVersionId).orElseThrow().getReadAt());
        assertEquals(originalReadAt, repository.findById(originalId).orElseThrow().getReadAt());
        assertEquals(3, repository.count());
        assertEquals(1, service.getUnreadCount("student-1"));
        assertEquals(1, service.getUnreadCount("student-2"));
    }

    @Test
    void skipsNonCandidateAndAllowsLaterCandidateForSameVersion() throws Exception {
        send(CANDIDATE.replace("true", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SKIPPED"))
                .andExpect(jsonPath("$.data.notificationId").value(nullValue()));
        assertEquals(0, repository.count());
        send(CANDIDATE).andExpect(status().isCreated());
        assertEquals(1, repository.count());
    }

    @Test
    void rejectsIncompleteBlankOversizedAndMalformedInputWithoutCreatingRows() throws Exception {
        List<String> invalidRequests = List.of(
                "{}", "null", "{broken",
                CANDIDATE.replace("student-1", " "),
                CANDIDATE.replace("notice-1", ""),
                CANDIDATE.replace("v1", " "),
                CANDIDATE.replace("student-1", "x".repeat(256)),
                CANDIDATE.replace("notice-1", "x".repeat(256)),
                CANDIDATE.replace("v1", "x".repeat(256)),
                CANDIDATE.replace("\"notify_candidate\":true", "\"notify_candidate\":null"),
                CANDIDATE.replace(",\"notify_candidate\":true", ""),
                CANDIDATE.replace("true", "\"invalid\"")
        );
        for (String body : invalidRequests) {
            send(body).andExpect(status().isBadRequest());
        }
        assertEquals(0, repository.count());
    }

    @Test
    void directServiceCallsAlsoRejectInvalidRecommendationInput() {
        assertThrows(ConstraintViolationException.class, () -> service.createFromRecommendation(null));
        assertThrows(ConstraintViolationException.class, () -> service.createFromRecommendation(
                new RecommendationNotificationRequest(" ", "notice-1", "v1", true)));
        assertEquals(0, repository.count());
    }

    @Test
    void concurrentIdenticalRecommendationsCreateExactlyOneNotification() throws Exception {
        int requests = 6;
        ExecutorService executor = Executors.newFixedThreadPool(requests);
        CountDownLatch ready = new CountDownLatch(requests);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < requests; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
                    return send(CANDIDATE).andReturn();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            int created = 0;
            UUID expectedId = null;
            for (Future<MvcResult> future : futures) {
                MvcResult result = future.get(15, TimeUnit.SECONDS);
                int statusCode = result.getResponse().getStatus();
                assertTrue(statusCode == 201 || statusCode == 200);
                if (statusCode == 201) created += 1;
                UUID id = notificationId(result);
                if (expectedId == null) expectedId = id;
                assertEquals(expectedId, id);
            }
            assertEquals(1, created);
            assertEquals(1, repository.count());
            assertEquals(1, service.getUnreadCount("student-1"));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void databaseWriteFailureIsNotReportedAsDuplicateAndRetryCanCreate() throws Exception {
        jdbcTemplate.execute("""
                CREATE TRIGGER reject_notification_insert BEFORE INSERT ON notifications
                BEGIN SELECT RAISE(ABORT, 'test insert failure'); END
                """);
        try {
            send(CANDIDATE).andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.payload.code").value("INTERNAL_ERROR"));
            assertEquals(0, repository.count());
        } finally {
            jdbcTemplate.execute("DROP TRIGGER reject_notification_insert");
        }
        send(CANDIDATE).andExpect(status().isCreated());
        assertEquals(1, repository.count());
    }

    @Test
    void storesRecommendationReasonAndKeepsFirstReasonOnDuplicate() throws Exception {
        String withReason = withReason(CANDIDATE, "장학금 관심 조건에 해당해요.");
        UUID id = notificationId(send(withReason).andExpect(status().isCreated()).andReturn());
        service.markRead("student-1", id);
        send(withReason(CANDIDATE, "재계산된 다른 이유"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DUPLICATE"));

        mockMvc.perform(get("/api/tools/haksapick/me/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].reason").value("장학금 관심 조건에 해당해요."))
                .andExpect(jsonPath("$.data.items[0].readAt").isString());
    }

    @Test
    void keepsDifferentReasonsForEachUserAndNoticeVersion() throws Exception {
        send(withReason(CANDIDATE, "사용자 1의 최초 추천 이유")).andExpect(status().isCreated());
        send(withReason(CANDIDATE.replace("v1", "v2"), "수정된 공지에 대한 추천 이유"))
                .andExpect(status().isCreated());
        send(withReason(CANDIDATE.replace("student-1", "student-2"), "사용자 2의 추천 이유"))
                .andExpect(status().isCreated());
        byte[] body = mockMvc.perform(get("/api/tools/haksapick/me/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andReturn().getResponse().getContentAsByteArray();
        var reasons = objectMapper.readTree(body).get("data").get("items");
        var values = new java.util.HashSet<String>();
        reasons.forEach(item -> values.add(item.get("reason").asText()));
        assertEquals(java.util.Set.of("사용자 1의 최초 추천 이유", "수정된 공지에 대한 추천 이유"), values);
    }

    @Test
    void acceptsMissingReasonAndRejectsOversizedReason() throws Exception {
        send(withReason(CANDIDATE, "x".repeat(2001))).andExpect(status().isBadRequest());
        assertEquals(0, repository.count());
        send(CANDIDATE).andExpect(status().isCreated());
        mockMvc.perform(get("/api/tools/haksapick/me/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].reason").value(nullValue()));
    }

    @Test
    void acceptsReasonAtMaximumLength() throws Exception {
        send(withReason(CANDIDATE, "x".repeat(2000))).andExpect(status().isCreated());
        mockMvc.perform(get("/api/tools/haksapick/me/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].reason").value("x".repeat(2000)));
    }

    private String withReason(String body, String reason) throws Exception {
        var request = (com.fasterxml.jackson.databind.node.ObjectNode) objectMapper.readTree(body);
        request.put("reason", reason);
        return objectMapper.writeValueAsString(request);
    }

    private org.springframework.test.web.servlet.ResultActions send(String body) throws Exception {
        return mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private UUID notificationId(MvcResult result) throws Exception {
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString())
                .get("data").get("notificationId").asText());
    }
}
