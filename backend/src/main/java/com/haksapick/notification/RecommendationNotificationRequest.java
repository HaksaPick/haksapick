package com.haksapick.notification;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;


import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RecommendationNotificationRequest(
        @JsonProperty("user_id") @NotBlank @Size(max = 255) String userId,
        @JsonProperty("notice_id") @NotBlank @Size(max = 255) String noticeId,
        @JsonProperty("content_version") @NotBlank @Size(max = 255) String contentVersion,
        @JsonProperty("notify_candidate") @NotNull Boolean notifyCandidate,
        @Size(max = 2000) String reason
) {
    public RecommendationNotificationRequest(String userId, String noticeId, String contentVersion, Boolean notifyCandidate) {
        this(userId, noticeId, contentVersion, notifyCandidate, null);
    }
}
