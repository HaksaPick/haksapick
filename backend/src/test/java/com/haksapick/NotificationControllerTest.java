package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:build/test-notification-api.db"
})
@AutoConfigureMockMvc
@Transactional
class NotificationControllerTest {
    @Autowired org.springframework.web.context.WebApplicationContext webContext;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder jwtEncoder;
    @org.junit.jupiter.api.BeforeEach
    void authenticateRequests() {
        mockMvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(webContext)
            .addFilters(webContext.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class))
            .defaultRequest(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/")
                .header("Authorization", "Bearer " + TestTokens.token(jwtEncoder, "student-1", ""))).build();
    }


    private static final Instant CREATED_AT = Instant.parse("2026-11-17T00:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private NotificationRepository repository;

    @Autowired
    private NotificationService service;

    @Test
    void listsCurrentUsersNotificationsWithNoticeInformationNewestFirst() throws Exception {
        Notification older = new Notification("student-1", "notice-1", "v1", CREATED_AT);
        Notification newer = new Notification("student-1", "notice-1", "v2",
                Instant.parse("2026-11-17T01:00:00Z"));
        repository.saveAll(List.of(older, newer,
                new Notification("student-2", "notice-2", "v1", CREATED_AT)));

        mockMvc.perform(get("/api/tools/haksapick/me/notifications").param("userId", "student-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(newer.getId().toString()))
                .andExpect(jsonPath("$.data.items[0].noticeId").value("notice-1"))
                .andExpect(jsonPath("$.data.items[0].noticeVersion").value("v2"))
                .andExpect(jsonPath("$.data.items[0].readAt").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].notice.title")
                        .value("2026학년도 동계방학 국가근로장학생 신청 안내"))
                .andExpect(jsonPath("$.data.items[1].id").value(older.getId().toString()))
                .andExpect(jsonPath("$.data.totalCount").value(2))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
    }

    @Test
    void returnsEmptyListAndZeroUnreadCount() throws Exception {
        mockMvc.perform(get("/api/tools/haksapick/me/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.totalCount").value(0));
        mockMvc.perform(get("/api/tools/haksapick/me/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));
    }

    @Test
    void countsOnlyCurrentUsersUnreadNotifications() throws Exception {
        Notification read = new Notification("student-1", "notice-1", "v1", CREATED_AT);
        repository.saveAll(List.of(read,
                new Notification("student-1", "notice-1", "v2", CREATED_AT),
                new Notification("student-2", "notice-2", "v1", CREATED_AT)));
        service.markRead("student-1", read.getId());

        mockMvc.perform(get("/api/tools/haksapick/me/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1));
    }

    @Test
    void marksNotificationReadAndReturnsSameTimeOnRepeat() throws Exception {
        Notification target = repository.save(
                new Notification("student-1", "notice-1", "v1", CREATED_AT));
        String path = "/api/tools/haksapick/me/notifications/" + target.getId() + "/read";
        String firstBody = mockMvc.perform(patch(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(target.getId().toString()))
                .andExpect(jsonPath("$.data.readAt").isString())
                .andReturn().getResponse().getContentAsString();
        String firstReadAt = objectMapper.readTree(firstBody).get("data").get("readAt").asText();

        mockMvc.perform(patch(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.readAt").value(firstReadAt));
        assertEquals(Instant.parse(firstReadAt),
                repository.findById(target.getId()).orElseThrow().getReadAt());
    }

    @Test
    void rejectsOtherUsersMissingAndMalformedNotificationIds() throws Exception {
        Notification otherUsers = repository.save(
                new Notification("student-2", "notice-1", "v1", CREATED_AT));

        mockMvc.perform(patch("/api/tools/haksapick/me/notifications/" + otherUsers.getId() + "/read"))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/tools/haksapick/me/notifications/" + UUID.randomUUID() + "/read"))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/tools/haksapick/me/notifications/invalid-id/read"))
                .andExpect(status().isBadRequest());
        assertNull(repository.findById(otherUsers.getId()).orElseThrow().getReadAt());
    }

    @Test
    void keepsNotificationHistoryWhenNoticeInformationIsUnavailable() throws Exception {
        repository.save(new Notification("student-1", "unavailable-notice", "v1", CREATED_AT));

        mockMvc.perform(get("/api/tools/haksapick/me/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].noticeId").value("unavailable-notice"))
                .andExpect(jsonPath("$.data.items[0].notice").value(nullValue()));
    }

    @Test
    void readsAllUnreadVersionsOfTheNoticeForCurrentUserAndPreservesHistory() throws Exception {
        Notification first = new Notification("student-1", "notice-1", "v1", CREATED_AT);
        Notification second = new Notification("student-1", "notice-1", "v2", CREATED_AT);
        Notification alreadyRead = new Notification("student-1", "notice-1", "v3", CREATED_AT);
        Notification differentNotice = new Notification("student-1", "notice-2", "v1", CREATED_AT);
        Notification otherUser = new Notification("student-2", "notice-1", "v1", CREATED_AT);
        repository.saveAll(List.of(first, second, alreadyRead, differentNotice, otherUser));
        Instant originalReadAt = service.markRead("student-1", alreadyRead.getId()).orElseThrow().getReadAt();

        String path = "/api/tools/haksapick/me/notifications/by-notice/notice-1/read";
        mockMvc.perform(patch(path).param("userId", "student-2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(2));

        Instant firstReadAt = repository.findById(first.getId()).orElseThrow().getReadAt();
        assertNotNull(firstReadAt);
        assertEquals(firstReadAt, repository.findById(second.getId()).orElseThrow().getReadAt());
        assertEquals(originalReadAt, repository.findById(alreadyRead.getId()).orElseThrow().getReadAt());
        assertNull(repository.findById(differentNotice.getId()).orElseThrow().getReadAt());
        assertNull(repository.findById(otherUser.getId()).orElseThrow().getReadAt());
        assertEquals(5, repository.count());

        mockMvc.perform(patch(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(0));
        assertEquals(firstReadAt, repository.findById(first.getId()).orElseThrow().getReadAt());
        mockMvc.perform(get("/api/tools/haksapick/me/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1));
    }

    @Test
    void openingNoticeWithoutLinkedNotificationsChangesNothing() throws Exception {
        Notification target = repository.save(
                new Notification("student-1", "notice-1", "v1", CREATED_AT));
        mockMvc.perform(patch("/api/tools/haksapick/me/notifications/by-notice/unlinked/read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(0));
        assertNull(repository.findById(target.getId()).orElseThrow().getReadAt());
    }
}
