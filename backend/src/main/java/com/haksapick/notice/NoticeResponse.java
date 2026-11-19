package com.haksapick.notice;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notification.*;


import java.util.List;

public record NoticeResponse(
        String id,
        String title,
        String category,
        String department,
        String publishedAt,
        String sourceUrl,
        String reason,
        List<String> tags
) {
}
