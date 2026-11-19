package com.haksapick.notice;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notification.*;


import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class NoticeController {

    private final NoticeService noticeService;

    public NoticeController(NoticeService noticeService) {
        this.noticeService = noticeService;
    }

    @GetMapping("/api/tools/haksapick/me/notices")
    public NoticeListResponse getNotices() {
        List<NoticeResponse> notices = noticeService.getNotices();

        return new NoticeListResponse(notices, notices.size(), null);
    }

    public record NoticeListResponse(
            List<NoticeResponse> items,
            int totalCount,
            String nextCursor
    ) {
    }
}
