package com.haksapick.notice;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notification.*;


import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class NoticeService {

    public List<NoticeResponse> getNotices() {
        // 예시 공지 두 건. 수집 담당 연동 시 이 메서드를 실제 데이터 조회로 교체한다.
        return List.of(
                new NoticeResponse(
                        "notice-1",
                        "2026학년도 동계방학 국가근로장학생 신청 안내",
                        "장학",
                        "학생과",
                        "2026-11-10T09:00:00+09:00",
                        "https://plus.cnu.ac.kr/html/kr/sub05/sub05_0501.html",
                        "관심 조건 “장학금”과 관련된 공지예요.",
                        List.of("장학금", "근로")
                ),
                new NoticeResponse(
                        "notice-2",
                        "동계 계절학기 수강신청 일정 및 유의사항",
                        "학사",
                        "학사지원과",
                        "2026-11-09T14:00:00+09:00",
                        "https://plus.cnu.ac.kr/html/kr/sub05/sub05_0501.html",
                        "관심 조건 “수강신청”과 관련된 공지예요.",
                        List.of("수강신청")
                )
        );
    }
}
