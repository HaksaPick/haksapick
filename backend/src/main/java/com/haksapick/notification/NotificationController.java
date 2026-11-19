package com.haksapick.notification;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;


import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/tools/haksapick/me/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final NoticeService noticeService;
    private final CurrentUser currentUser;
    private final NotificationEvents notificationEvents;

    public NotificationController(NotificationService notificationService,
            NoticeService noticeService, CurrentUser currentUser, NotificationEvents notificationEvents) {
        this.notificationService = notificationService;
        this.noticeService = noticeService;
        this.currentUser = currentUser;
        this.notificationEvents = notificationEvents;
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> events() {
        return ResponseEntity.ok().cacheControl(CacheControl.noCache())
                .body(notificationEvents.subscribe(currentUser.getId(), currentUser.getSessionExpiresAt()));
    }

    @GetMapping
    public NotificationListResponse getNotifications() {
        Map<String, NoticeResponse> notices = noticeService.getNotices().stream()
                .collect(Collectors.toMap(NoticeResponse::id, Function.identity()));
        List<NotificationResponse> items = notificationService.getNotifications(currentUser.getId())
                .stream()
                .map(notification -> new NotificationResponse(
                        notification.getId(),
                        notification.getNoticeId(),
                        notification.getNoticeVersion(),
                        notification.getCreatedAt(),
                        notification.getReadAt(),
                        notification.getReason(),
                        notices.get(notification.getNoticeId())))
                .toList();
        return new NotificationListResponse(items, items.size(), null);
    }

    @GetMapping("/unread-count")
    public UnreadCountResponse getUnreadCount() {
        return new UnreadCountResponse(notificationService.getUnreadCount(currentUser.getId()));
    }

    @PatchMapping("/{notificationId}/read")
    public ReadResponse markRead(@PathVariable("notificationId") UUID notificationId) {
        Notification notification = notificationService.markRead(currentUser.getId(), notificationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "알림을 찾을 수 없어요."));
        return new ReadResponse(notification.getId(), notification.getReadAt());
    }

    @PatchMapping("/by-notice/{noticeId}/read")
    public ReadByNoticeResponse markReadByNotice(@PathVariable("noticeId") String noticeId) {
        return new ReadByNoticeResponse(
                notificationService.markReadByNotice(currentUser.getId(), noticeId));
    }

    @PatchMapping("/by-notice/read")
    public ReadByNoticeResponse markReadByNoticeQuery(
            @RequestParam("noticeId") @NotBlank @Size(max = 255) String noticeId) {
        return markReadByNotice(noticeId);
    }

    public record NotificationListResponse(
            List<NotificationResponse> items, int totalCount, String nextCursor) {}

    public record NotificationResponse(
            UUID id, String noticeId, String noticeVersion,
            Instant createdAt, Instant readAt, String reason, NoticeResponse notice) {}

    public record UnreadCountResponse(long unreadCount) {}

    public record ReadResponse(UUID id, Instant readAt) {}

    public record ReadByNoticeResponse(int updatedCount) {}
}
