package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:build/test-notification-service.db")
class NotificationServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-11-17T00:00:00Z");

    @Autowired
    private NotificationService service;

    @SpyBean
    private NotificationRepository repository;

    @BeforeEach
    @AfterEach
    void clearTestData() {
        repository.deleteAll();
    }

    @Test
    void returnsPersistedReadTimeAndKeepsItOnRepeat() {
        Notification target = new Notification("student-1", "notice-1", "v1", CREATED_AT);
        repository.saveAll(List.of(
                target,
                new Notification("student-1", "notice-1", "v2", CREATED_AT)
        ));
        assertEquals(2, service.getNotifications("student-1").size());
        assertEquals(2, service.getUnreadCount("student-1"));

        Notification first = service.markRead("student-1", target.getId()).orElseThrow();
        Instant firstReadAt = first.getReadAt();
        assertNotNull(firstReadAt);
        Notification repeated = service.markRead("student-1", target.getId()).orElseThrow();

        assertEquals(firstReadAt, repeated.getReadAt());
        assertEquals(firstReadAt, repository.findById(target.getId()).orElseThrow().getReadAt());
        assertEquals(1, service.getUnreadCount("student-1"));
        assertEquals(2, service.getNotifications("student-1").size());
    }

    @Test
    void doesNotExposeOrModifyAnotherUsersNotification() {
        Notification target = repository.save(
                new Notification("student-2", "notice-1", "v1", CREATED_AT));

        assertTrue(service.getNotifications("student-1").isEmpty());
        assertEquals(0, service.getUnreadCount("student-1"));
        assertTrue(service.markRead("student-1", target.getId()).isEmpty());
        assertTrue(service.markRead("student-1", UUID.randomUUID()).isEmpty());
        assertNull(repository.findById(target.getId()).orElseThrow().getReadAt());
        assertEquals(1, service.getUnreadCount("student-2"));
    }

    @Test
    void rollsBackReadUpdateIfResultLookupFails() {
        Notification target = repository.save(
                new Notification("student-1", "notice-1", "v1", CREATED_AT));
        doAnswer(invocation -> {
            Notification updated = repository.findById(target.getId()).orElseThrow();
            assertNotNull(updated.getReadAt());
            throw new IllegalStateException("테스트용 결과 조회 실패");
        }).when(repository).findByIdAndUserId(target.getId(), "student-1");

        assertThrows(IllegalStateException.class,
                () -> service.markRead("student-1", target.getId()));

        assertNull(repository.findById(target.getId()).orElseThrow().getReadAt());
        assertEquals(1, repository.countByUserIdAndReadAtIsNull("student-1"));
    }

    @Test
    void rollsBackNewNotificationIfResultLookupFails() {
        doAnswer(invocation -> {
            assertEquals(1, repository.count());
            throw new IllegalStateException("테스트용 생성 결과 조회 실패");
        }).when(repository).findByUserIdAndNoticeIdAndNoticeVersion("student-1", "notice-1", "v1");

        assertThrows(IllegalStateException.class, () -> service.createFromRecommendation(
                new RecommendationNotificationRequest("student-1", "notice-1", "v1", true)));
        assertEquals(0, repository.count());
    }
}
