# C 기능·연동 명세

**v0.2 · 2026-11-19 · 개발 가이드 전환 기준 · 팀 협의용**

공지 표시·알림·읽음·기록을 예시 데이터와 로컬 DB로 검증하는 C 구현이다. 기술 구성과 인증을 가이드에 맞춰 전환한다. 지정 CommonResponse는 정의 수령·어댑터 연결이 남아 있으며, 화면설계 v0.1의 알림·맞춤 공지 화면은 실제 프론트에 적용했다(관심 조건 대화 화면 제외).

## 1. 담당 범위와 현재 상태

C는 공지 조회·사이트 내부 알림·읽음·알림 기록 관리에 필요한 프론트와 백엔드를 담당한다.

| 기능 | 구현·한계 |
|---|---|
| 공지 목록 | 예시 공지의 제목·게시일·분류·부서·이유·태그 표시. 실제 크롤링·추천 연결 아님 |
| 원문·읽음 | 원문 새 탭, 공지별 연결 알림 또는 개별 알림 읽음 |
| 알림 생성 | 추천 결과 입력 검증, 사용자·공지·버전 중복 방지, DB 저장 |
| 조회·기록 | 전체·미확인, 개수, 최초 읽음 시각·기록 보존 |
| 실시간 | 트랜잭션 완료 후 SSE 변경 신호, Bearer fetch 스트림 수신 후 재조회 |
| 인증 | 검증된 JWT sub로 사용자 분리. dev 전용 게스트 부트스트랩 |
| 상태 | 로딩·빈 결과·조회 오류·쓰기 결과 불명확·재연결 처리 |

화면설계 v0.1의 상단 메뉴·P-01 알림·P-02 맞춤 공지·상태 표시를 실제 프론트에 반영했다. P-03 관심 조건 대화·적용 화면은 담당·API 확정 전이라 ‘준비 중’ 안내만 둔다. 실제 수집·추천·LLM·관심 조건 저장은 다른 담당과 연동한다.

## 2. 전체 흐름과 데이터 책임

```text
로컬 개발
  → dev 게스트 부트스트랩(기존 연결 쿠키 재사용 가능)
  → 메모리의 access token
  → Authorization: Bearer로 현재 사용자 확인·공지·알림 요청
  → 서명·issuer·audience·만료 검증
  → JWT sub 소유자의 상태 조회·저장

플랫폼 연동
  → 호스트 tokenProvider가 플랫폼 JWT 공급
  → Backend가 외부 공개 JWK와 발급자·audience 검증
  → 지정 CommonResponse 어댑터를 통한 요청·응답

추천 전달 서버
  → notice:notify 권한의 서비스 JWT
  → 입력 검증·버전별 중복 방지·DB 저장
  → 커밋 후 SSE 신호
  → 프론트 재조회
```

| 영역 | 책임 | 연결할 내용 |
|---|---|---|
| 수집·관리 | 공지 원본·ID·변경 감지·버전 | 표시 데이터·실제 개별 URL·ID 유지 기준 |
| 개인화·추천 | 조건·추천·이유·후보 판단 | 공통 사용자 ID·버전·전달·최종 알림 책임 |
| C | 표시·알림 생성/조회·읽음·기록 | 공급 계약과 사용자별 상태 |
| 공통 기반 | 플랫폼 인증·응답·환경 | tokenProvider, issuer/JWK/audience, CommonResponse |

게스트 발급기는 독립 실행용 개발 도구이며 공통 로그인 서버 담당을 C로 확정한 것이 아니다. 대화·설정·학적 입력·피드백의 화면·서버 담당은 기능 단위 분담에 맞춰 협의한다.

## 3. 동작 정책

| 상황 | 처리 |
|---|---|
| 후보 true | 알림 생성 시도 |
| 후보 false | 생성만 건너뜀, 기존 기록 유지 |
| 같은 사용자·공지·버전 재전달 | 기존 알림 반환·이유 보존 |
| 새 버전·후보 true | 별도 알림 생성 |
| 공지 목록 원문 | 해당 사용자의 공지에 연결된 모든 버전 미확인 읽음 |
| 알림 제목·수동 읽음 | 그 알림 한 건 읽음 |
| 이미 읽음 | 최초 읽음 시각 유지 |
| 읽은 기록 | 전체 목록 보존 |
| 연결 공지 없음 | 알림 유지·공지 확인 불가 |
| 쓰기 응답 유실 | 서버 상태 재조회, 성공·실패 단정하지 않음 |
| 저장·읽음 실제 변경 | 트랜잭션 완료 후 SSE |

추천 철회·조건 변경에 따른 기록 처리·보관 기간과 어떤 공지 수정을 재알림할지는 협의 사항이다. 인증 방식 전환 때문에 위 정책을 바꾸지 않는다.

## 4. 데이터 계약과 DB

### 표시·전달 데이터

| 데이터 | 주요 값 |
|---|---|
| 공지 | id, title, category, department, publishedAt, sourceUrl, reason, tags |
| 알림 | id, noticeId, noticeVersion, createdAt, readAt, 생성 당시 reason, notice 또는 null |
| 추천 입력 | user_id, notice_id, content_version, notify_candidate, 선택 reason |
| 현재 사용자 | JWT sub와 만료. GET me 데이터는 userId, guest, expiresAt |

목록은 items·totalCount·nextCursor 구조다. 현재 전체 조회·프론트 필터이며 nextCursor=null이다. 상세 요청·응답·길이·널 허용은 루트 API_SPEC.md를 따른다.

### notifications

| 열 | SQL 선언 | 필수·의미 |
|---|---|---|
| id | VARCHAR(36) | PK, 서버 알림 UUID |
| user_id | VARCHAR(255) | 필수, 공통 사용자 ID |
| notice_id | VARCHAR(255) | 필수, 공지 ID |
| notice_version | VARCHAR(255) | 필수, 입력 content_version |
| created_at | TIMESTAMP | 필수, 서버 생성 시각 |
| read_at | TIMESTAMP | 선택, 최초 읽음·미확인 null |
| reason | VARCHAR(2000) | 선택, 생성 당시 이유 |

`(user_id, notice_id, notice_version)` 유일 제약으로 동시 중복도 보호한다. SQLite VARCHAR 선언만으로 길이가 제한되지는 않아 API에서 검증한다. 제목·URL은 조회 시 공지 정보에 연결하며 과거 원문 스냅샷 보존은 미정이다.

### guest_sessions

| 열 | SQL 선언 | 용도 |
|---|---|---|
| token_hash | VARCHAR(64) | PK, 개발용 게스트 연결 쿠키의 해시 |
| user_id | VARCHAR(36) | 개발 게스트 UUID |
| csrf_token | VARCHAR(43) | 기존 DB 호환을 위해 유지한 열. 새 Bearer 사용자 API 인증에 사용하지 않음 |
| expires_at | TIMESTAMP | 게스트 연결 만료 |

기존 DB·게스트 연결을 지우지 않는다. 일반 API는 이 테이블의 쿠키를 Bearer 대신 인정하지 않는다. JWT access token은 기본 600초이고 개발용 연결은 30일로 별도다.

현재 사용자·공지 테이블의 외래키는 없다. 각 담당의 저장 구조를 C에서 새로 확정하지 않는다. 공통 ID·실재 확인·데이터 전달 순서를 통합 시 합의한다.

## 5. API·응답 규격

희망 기준 경로는 `/api/tools/haksapick`이다. 모든 사용자 API와 내부 추천 요청은 Bearer를 사용한다. 내부 요청은 추가로 `notice:notify` 권한이 필요하다. dev 부트스트랩만 개발 프로필의 공개 진입점이다.

| 방식 | 상대 경로 | 용도 |
|---|---|---|
| POST | /dev/guest-sessions | dev 게스트 JWT 발급·재발급 |
| GET | /me | 토큰의 현재 사용자·만료 |
| GET | /me/notices | 공지 목록 |
| GET | /me/notifications | 알림 목록 |
| GET | /me/notifications/unread-count | 미확인 개수 |
| PATCH | /me/notifications/{notificationId}/read | 개별 읽음 |
| PATCH | /me/notifications/by-notice/read?noticeId=… | 공지별 읽음 |
| GET | /me/notifications/events | Bearer SSE 스트림 |
| POST | /internal/recommendations/notifications | 권한 있는 추천 전달 서버의 생성 요청 |

**정확한 지정 CommonResponse는 미제공이다.** dev 어댑터의 성공은 data, 오류는 payload의 code/message다. 이 임시 외피를 플랫폼 형식으로 승인된 것으로 표현하지 않는다. 비개발에서는 플랫폼 Backend 어댑터와 Frontend responseAdapter를 연결한다.

SSE 성공은 text/event-stream으로 유지하고 JSON 외피에 감싸지 않는다. 인증 실패는 연결 전 JSON 오류다. native EventSource나 URL 토큰 대신 인증된 fetch 스트림을 사용한다. 상세 스키마·HTTP 상태는 루트 API_SPEC.md가 현재 기준이다.

## 6. 가이드 선택과 영향

| 항목 | 적용·영향 |
|---|---|
| Frontend | React18·TypeScript5.7·Vite6·Tailwind4, frontend/로 이동 |
| Backend | Java17·Boot3.3.10·Gradle 유지, JWT resource server 추가 |
| 사용자 식별 | 플랫폼 토큰의 sub 기준. dev는 쿠키 연결에서 짧은 Bearer를 발급 |
| 응답 | 어댑터 교체 지점 분리, 지정 CommonResponse 수령·연결 대기 |
| SQLite | 기존 저장·읽음·버전 제약 유지. 통합 DB는 협의 |
| SSE | 이벤트·재조회 정책 유지, Authorization 헤더를 지원하는 수신 방식으로 변경 |
| 제출 | manifest·README·API_SPEC·환경 목록·검증 결과와 소스 전용 ZIP |

JWT를 사용한다고 회원가입·비밀번호 화면을 추가하지 않는다. 실제 플랫폼 토큰과 공통 사용자 식별의 연결은 제공된 인증 체계에 맞춘다. 개발 서명키·DB·쿠키·토큰 실값은 제출하지 않는다.

## 7. 실행·검증

프로젝트 루트에서 프론트는 `frontend/`로 이동해 npm ci, npm run dev를 실행한다. 백엔드는 `backend/`에서 Java17로 `./gradlew bootRun --args='--spring.profiles.active=dev --server.address=127.0.0.1'`을 실행한다. Windows는 gradlew.bat를 사용한다.

검증은 Frontend의 npm run typecheck/test/lint/build, Backend의 gradlew clean test build로 수행한다. 실제 결과·개수·HTTP 확인은 루트 TEST_RESULT.md에 기록한다. 과거 47/52개 테스트 기록을 새 전환 검증으로 재사용하지 않는다.

환경변수 목록은 ENV.template.md, 버전·축·경로는 tool-manifest.json, 제출 금지 파일 제외는 tools/package_submission.py를 따른다. ZIP 생성은 SR 업로드가 아니다.

## 8. 협의·보완 사항

| 항목 | 남은 내용 |
|---|---|
| CommonResponse | 원본 클래스·성공/예외 필드 수령 후 두 응답 어댑터 연결·검증 |
| 플랫폼 인증 | issuer/JWK/audience·tokenProvider·서비스 scope의 실제 설정 |
| 화면 담당 | 대화·설정·학적·피드백의 프론트/백엔드 담당 |
| 공통 ID·버전 | 사용자 ID와 공지 ID 유지, 수정·재알림 기준 |
| 추천 전달 | 최종 후보 판단, 호출 주체·형식·재시도·실재 확인 |
| 기록 | 추천 철회·공지 삭제·설정 변경 후 보존 정책 |
| 공통 프로젝트 | 희망 메뉴/API의 제품 최종 경로·배포·통합 DB·SSE 중계 |
| 화면 보완 | 잘못된 URL 안내, 추가 추천 정보 표시, 규모별 페이지네이션, 새 디자인 승인 |

가이드의 적용 가능한 C 코드·제출물 항목과 외부 플랫폼 규격 대기를 구분한다. 최종 플랫폼 연동과 SR 검증·운영 반영 완료를 선행해서 주장하지 않는다.
