package com.haksapick.notification;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;


import java.time.Instant;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    List<Notification> findByUserIdOrderByCreatedAtDesc(String userId);

    Optional<Notification> findByIdAndUserId(UUID id, String userId);

    long countByUserIdAndReadAtIsNull(String userId);

    Optional<Notification> findByUserIdAndNoticeIdAndNoticeVersion(
            String userId, String noticeId, String noticeVersion);

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO notifications (id, user_id, notice_id, notice_version, created_at, read_at, reason)
            VALUES (:id, :userId, :noticeId, :noticeVersion, :createdAt, NULL, :reason)
            ON CONFLICT (user_id, notice_id, notice_version) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("noticeId") String noticeId,
            @Param("noticeVersion") String noticeVersion,
            @Param("createdAt") Timestamp createdAt,
            @Param("reason") String reason
    );

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Notification n
            set n.readAt = :readAt
            where n.id = :id
              and n.userId = :userId
              and n.readAt is null
            """)
    int markReadIfUnread(
            @Param("id") UUID id,
            @Param("userId") String userId,
            @Param("readAt") Instant readAt
    );

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Notification n
            set n.readAt = :readAt
            where n.noticeId = :noticeId
              and n.userId = :userId
              and n.readAt is null
            """)
    int markReadByNoticeIfUnread(
            @Param("noticeId") String noticeId,
            @Param("userId") String userId,
            @Param("readAt") Instant readAt
    );
}
