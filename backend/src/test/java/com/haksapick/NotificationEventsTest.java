package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:build/test-notification-events.db"
})
@AutoConfigureMockMvc
class NotificationEventsTest {
    @Autowired org.springframework.web.context.WebApplicationContext webContext;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder jwtEncoder;
    @org.junit.jupiter.api.BeforeEach
    void authenticateRequests() {
        mockMvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(webContext)
            .addFilters(webContext.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class))
            .defaultRequest(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/")
                .header("Authorization", "Bearer " + TestTokens.token(jwtEncoder, "student-1", ""))).build();
    }


    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NotificationService service;

    @Autowired
    private NotificationRepository repository;

    @Autowired
    private NotificationEvents events;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<MvcResult> streams = new ArrayList<>();

    @BeforeEach
    void clearData() {
        repository.deleteAll();
    }

    @AfterEach
    void closeStreams() {
        for (MvcResult stream : streams) {
            if (stream.getRequest().isAsyncStarted()) stream.getRequest().getAsyncContext().complete();
        }
        repository.deleteAll();
    }

    @Test
    void connectsToEventStreamAndReceivesChangesOnlyAfterCommit() throws Exception {
        MvcResult stream = connect();
        assertTrue(stream.getResponse().getContentAsString().contains("event:connected"));
        new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
            service.createFromRecommendation(candidate("student-1", "v1", true));
            assertEquals(0, changeCount(stream));
        });
        assertEquals(1, changeCount(stream));
    }

    @Test
    void rolledBackNotificationDoesNotSendChangeEvent() throws Exception {
        MvcResult stream = connect();
        new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
            service.createFromRecommendation(candidate("student-1", "v1", true));
            transaction.setRollbackOnly();
        });
        assertEquals(0, repository.count());
        assertEquals(0, changeCount(stream));
    }

    @Test
    void duplicateAndSkippedRecommendationsDoNotSendExtraEvents() throws Exception {
        MvcResult stream = connect();
        service.createFromRecommendation(candidate("student-1", "v1", true));
        service.createFromRecommendation(candidate("student-1", "v1", true));
        service.createFromRecommendation(candidate("student-1", "v2", false));
        assertEquals(1, changeCount(stream));
    }

    @Test
    void receivesOnlyCurrentUsersEventsAcrossMultipleConnections() throws Exception {
        MvcResult first = connect();
        MvcResult second = connect();
        service.createFromRecommendation(candidate("student-2", "v1", true));
        assertEquals(0, changeCount(first));
        assertEquals(0, changeCount(second));
        service.createFromRecommendation(candidate("student-1", "v1", true));
        assertEquals(1, changeCount(first));
        assertEquals(1, changeCount(second));
    }

    @Test
    void readChangesAlsoNotifyOtherTabsAndRepeatedReadsAreQuiet() throws Exception {
        MvcResult stream = connect();
        NotificationService.CreationResult created = service.createFromRecommendation(candidate("student-1", "v1", true));
        assertNotNull(created.notificationId());
        service.markRead("student-1", created.notificationId());
        service.markRead("student-1", created.notificationId());
        assertEquals(2, changeCount(stream));
        service.createFromRecommendation(candidate("student-1", "v2", true));
        service.markReadByNotice("student-1", "notice-1");
        service.markReadByNotice("student-1", "notice-1");
        assertEquals(4, changeCount(stream));
    }

    @Test
    void heartbeatKeepsConnectionAliveWithoutSendingNotificationChange() throws Exception {
        MvcResult stream = connect();
        events.heartbeat();
        assertTrue(stream.getResponse().getContentAsString().contains(":keepalive"));
        assertEquals(0, changeCount(stream));
    }

    private MvcResult connect() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/tools/haksapick/me/notifications/events").param("userId", "student-2"))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn();
        streams.add(result);
        return result;
    }

    private long changeCount(MvcResult stream) {
        return new String(stream.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8).lines()
                .filter(line -> line.equals("event:notifications-changed")).count();
    }

    private RecommendationNotificationRequest candidate(String userId, String version, boolean notify) {
        return new RecommendationNotificationRequest(userId, "notice-1", version, notify);
    }
}
