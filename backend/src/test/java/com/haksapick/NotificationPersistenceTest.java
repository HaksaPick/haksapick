package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:build/test-notifications.db")
@Transactional
class NotificationPersistenceTest {

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void storesAndLoadsUnreadNotification() {
        Instant createdAt = Instant.parse("2026-11-17T00:00:00.123Z");
        Notification notification = new Notification("student-1", "notice-1", "v1", createdAt);
        entityManager.persist(notification);
        entityManager.flush();
        UUID id = notification.getId();
        assertNotNull(id);
        entityManager.clear();

        Notification loaded = entityManager.find(Notification.class, id);
        assertNotNull(loaded);
        assertEquals("student-1", loaded.getUserId());
        assertEquals("notice-1", loaded.getNoticeId());
        assertEquals("v1", loaded.getNoticeVersion());
        assertEquals(createdAt, loaded.getCreatedAt());
        assertNull(loaded.getReadAt());
    }

    @Test
    void rejectsDuplicateNotificationForSameUserNoticeAndVersion() {
        Instant createdAt = Instant.parse("2026-11-17T00:00:00Z");
        entityManager.persist(new Notification("student-1", "notice-1", "v1", createdAt));
        entityManager.flush();

        entityManager.persist(new Notification("student-1", "notice-1", "v1", createdAt));
        assertThrows(PersistenceException.class, entityManager::flush);
    }

    @Test
    void allowsNewNoticeVersionsAndDifferentUsers() {
        Instant createdAt = Instant.parse("2026-11-17T00:00:00Z");
        entityManager.persist(new Notification("student-1", "notice-1", "v1", createdAt));
        entityManager.persist(new Notification("student-1", "notice-1", "v2", createdAt));
        entityManager.persist(new Notification("student-2", "notice-1", "v1", createdAt));
        entityManager.flush();
        entityManager.clear();

        long count = entityManager.createQuery("select count(n) from Notification n", Long.class)
                .getSingleResult();
        assertEquals(3L, count);
    }
}
