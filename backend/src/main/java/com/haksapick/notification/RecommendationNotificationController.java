package com.haksapick.notification;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;


import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tools/haksapick/internal/recommendations/notifications")
public class RecommendationNotificationController {

    private final NotificationService notificationService;

    public RecommendationNotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping
    public ResponseEntity<NotificationService.CreationResult> create(
            @Valid @RequestBody RecommendationNotificationRequest request) {
        NotificationService.CreationResult result = notificationService.createFromRecommendation(request);
        HttpStatus status = result.status() == NotificationService.CreationStatus.CREATED
                ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result);
    }
}
