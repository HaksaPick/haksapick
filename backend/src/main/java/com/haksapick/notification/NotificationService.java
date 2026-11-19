package com.haksapick.notification;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;


import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class NotificationService {

    private final NotificationRepository repository;
    private final ApplicationEventPublisher events;

    public NotificationService(NotificationRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
    }

    @Transactional
    public CreationResult createFromRecommendation(@Valid @NotNull RecommendationNotificationRequest request) {
        if (!request.notifyCandidate()) {
            return new CreationResult(CreationStatus.SKIPPED, null);
        }
        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        // 먼저 삽입을 시도하고, 동일한 사용자·공지·버전의 충돌만 DB에서 처리한다.
        int inserted = repository.insertIfAbsent(
                UUID.randomUUID().toString(), request.userId(), request.noticeId(),
                request.contentVersion(), Timestamp.from(createdAt), request.reason());
        Notification notification = repository.findByUserIdAndNoticeIdAndNoticeVersion(
                request.userId(), request.noticeId(), request.contentVersion()).orElseThrow();
        publishChangeIfUpdated(request.userId(), inserted);
        CreationStatus status = inserted == 1 ? CreationStatus.CREATED : CreationStatus.DUPLICATE;
        return new CreationResult(status, notification.getId());
    }

    @Transactional(readOnly = true)
    public List<Notification> getNotifications(String userId) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(String userId) {
        return repository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public Optional<Notification> markRead(String userId, UUID notificationId) {
        Instant readAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        int updated = repository.markReadIfUnread(notificationId, userId, readAt);
        publishChangeIfUpdated(userId, updated);
        // 이미 읽은 알림도 저장된 최초 읽음 시각을 돌려준다.
        return repository.findByIdAndUserId(notificationId, userId);
    }

    @Transactional
    public int markReadByNotice(String userId, String noticeId) {
        Instant readAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        int updated = repository.markReadByNoticeIfUnread(noticeId, userId, readAt);
        publishChangeIfUpdated(userId, updated);
        return updated;
    }

    private void publishChangeIfUpdated(String userId, int updated) {
        if (updated > 0) events.publishEvent(new NotificationEvents.Changed(userId));
    }

    public enum CreationStatus { CREATED, DUPLICATE, SKIPPED }

    public record CreationResult(CreationStatus status, UUID notificationId) {}
}
