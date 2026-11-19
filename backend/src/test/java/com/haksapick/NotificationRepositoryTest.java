package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:build/test-notifications.db")
@Transactional
class NotificationRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-11-17T00:00:00Z");

    @Autowired
    private NotificationRepository repository;

    @Test
    void listsOnlyRequestedUsersNotificationsNewestFirst() {
        Notification older = new Notification("student-1", "notice-1", "v1", CREATED_AT);
        Notification newer = new Notification("student-1", "notice-1", "v2",
                Instant.parse("2026-11-17T01:00:00Z"));
        Notification otherUsers = new Notification("student-2", "notice-1", "v1",
                Instant.parse("2026-11-17T02:00:00Z"));
        repository.saveAll(List.of(older, newer, otherUsers));

        List<Notification> result = repository.findByUserIdOrderByCreatedAtDesc("student-1");

        assertEquals(2, result.size());
        assertEquals(newer.getId(), result.get(0).getId());
        assertEquals(older.getId(), result.get(1).getId());
    }

    @Test
    void findsNotificationOnlyForItsOwner() {
        Notification notification = repository.save(
                new Notification("student-1", "notice-1", "v1", CREATED_AT));

        assertEquals(notification.getId(), repository.findByIdAndUserId(
                notification.getId(), "student-1").orElseThrow().getId());
        assertTrue(repository.findByIdAndUserId(notification.getId(), "student-2").isEmpty());
        assertTrue(repository.findByIdAndUserId(UUID.randomUUID(), "student-1").isEmpty());
    }

    @Test
    void marksUnreadNotificationOnceAndCountsEachUsersUnreadNotifications() {
        Notification target = new Notification("student-1", "notice-1", "v1", CREATED_AT);
        repository.saveAll(List.of(
                target,
                new Notification("student-1", "notice-1", "v2", CREATED_AT),
                new Notification("student-2", "notice-1", "v1", CREATED_AT)
        ));
        assertEquals(2, repository.countByUserIdAndReadAtIsNull("student-1"));
        assertEquals(1, repository.countByUserIdAndReadAtIsNull("student-2"));

        Instant firstReadAt = Instant.parse("2026-11-17T03:00:00.123Z");
        assertEquals(1, repository.markReadIfUnread(target.getId(), "student-1", firstReadAt));
        assertEquals(0, repository.markReadIfUnread(target.getId(), "student-1",
                Instant.parse("2026-11-17T04:00:00Z")));

        Notification loaded = repository.findByIdAndUserId(target.getId(), "student-1").orElseThrow();
        assertEquals(firstReadAt, loaded.getReadAt());
        assertEquals(1, repository.countByUserIdAndReadAtIsNull("student-1"));
        assertEquals(1, repository.countByUserIdAndReadAtIsNull("student-2"));
        assertEquals(3, repository.count());
    }

    @Test
    void cannotMarkAnotherUsersNotificationRead() {
        Notification notification = repository.save(
                new Notification("student-2", "notice-1", "v1", CREATED_AT));
        Instant readAt = Instant.parse("2026-11-17T03:00:00Z");

        assertEquals(0, repository.markReadIfUnread(notification.getId(), "student-1", readAt));
        assertEquals(0, repository.markReadIfUnread(UUID.randomUUID(), "student-1", readAt));
        Notification loaded = repository.findByIdAndUserId(
                notification.getId(), "student-2").orElseThrow();
        assertNull(loaded.getReadAt());
        assertEquals(1, repository.countByUserIdAndReadAtIsNull("student-2"));
    }
}
