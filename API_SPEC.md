# HaksaPick C API 명세

v0.2 · 2026-11-19 · 가이드 전환 계약

## 1. 개요·인증

toolCode는 `HAKSAPICK_C`, 희망 basePath는 `/api/tools/haksapick`이다. Frontend는 `/api`로 Backend에 접근하고 Core를 직접 호출하지 않는다. JSON은 UTF-8, 날짜는 타임존을 포함한 ISO 8601이다. 기존 `/api/v1`와 쿠키·CSRF 보호 요청은 새 계약으로 교체한다.

사용자 요청은 `Authorization: Bearer <access_token>`을 사용한다. 서버가 서명·issuer·audience·만료를 검증한 JWT의 `sub`를 현재 사용자 ID로 사용한다. 임의 사용자 ID 쿼리로 조회 소유자를 바꾸지 않는다.

운영 토큰은 플랫폼에서 공급한다. Backend 검증 설정은 `CAMPUS_JWT_ISSUER_URI`, `CAMPUS_JWT_JWK_SET_URI`, `CAMPUS_JWT_AUDIENCE`다. 실제 값은 문서에 넣지 않는다. Frontend의 `window.haksapickHost` 연결은 README를 참조한다.

## 2. 개발용 부트스트랩

호스트 토큰 공급자는 로그아웃·계정 변경 후 `subscribeAuthChange`로 즉시 통지한다. 프론트는 기존 요청 세대·화면 목록·SSE를 무효화한다. 새 주체를 발견한 첫 요청도 이전 화면의 쓰기를 새 주체로 보내지 않는다. 인터페이스는 README와 frontend/src/types.ts를 따른다.

`POST /api/tools/haksapick/dev/guest-sessions`는 **dev 전용**이다. 요청 본문은 없다. 유효한 개발 게스트 쿠키가 있으면 같은 사용자, 없으면 새 게스트의 JWT를 발급한다. 쿠키는 `/api`의 HttpOnly 연결 자격증명이며 일반 API는 이 쿠키만으로 인증하지 않는다.

성공 데이터:

```json
{
  "accessToken": "<개발용 JWT>",
  "userId": "<게스트 ID>",
  "guest": true,
  "expiresAt": "2026-11-19T00:10:00Z"
}
```

access token 기본 유효기간은 600초이며 기존 게스트 연결 만료를 넘지 않는다. 게스트 연결 30일과 토큰 만료를 구분한다. 개발 서명키는 메모리에서 생성하고 제출하지 않는다. 비개발 환경에는 이 발급기가 없다.

## 3. 응답 어댑터·외부 의존

**지정 CommonResponse 원본은 아직 제공받지 않았다.** 아래는 로컬 검증용 형식이며 플랫폼 최종 규격이라고 주장하지 않는다.

dev 성공:

```json
{ "data": { "unreadCount": 3 } }
```

dev 오류:

```json
{ "payload": { "code": "<오류 코드>", "message": "<사용자용 설명>" } }
```

Backend는 `ApiResponseAdapter.success(Object)` / `error(String, String)`에서 외피를 교체한다. 비개발에서는 지정 CommonResponse 객체를 반환하는 어댑터가 등록돼야 시작한다. Frontend에도 해당 형식의 `responseAdapter.unwrap`/`error`를 연결한다. 임시 `data`/`payload`를 제품 지정 규격으로 간주하지 않는다.

아래의 성공 응답은 **외피 안의 데이터**다. SSE 성공은 JSON이 아닌 `text/event-stream`이며 스트림 전체를 JSON data에 감싸지 않는다. 연결 전 인증·권한 오류는 JSON 오류 어댑터를 사용한다. 제출 시 스트리밍 형태와 게이트웨이 지원을 따로 확인한다.

## 4. API 목록

아래 경로는 `/api/tools/haksapick` 뒤에 붙인다.

| 방식 | 상대 경로 | 인증 | 성공 데이터 |
|---|---|---|---|
| POST | `/dev/guest-sessions` | dev 공개 부트스트랩 | accessToken, userId, guest, expiresAt |
| GET | `/me` | Bearer | userId, guest, expiresAt |
| GET | `/me/notices` | Bearer | 공지 목록 |
| GET | `/me/notifications` | Bearer | 알림 목록 |
| GET | `/me/notifications/unread-count` | Bearer | unreadCount |
| PATCH | `/me/notifications/{notificationId}/read` | Bearer | id, readAt |
| PATCH | `/me/notifications/by-notice/read?noticeId=…` | Bearer | updatedCount |
| GET | `/me/notifications/events` | Bearer | SSE 스트림 |
| POST | `/internal/recommendations/notifications` | Bearer + notice:notify | status, notificationId |

공지 ID는 쿼리 값으로 URL 인코딩한다. 내부 생성은 서비스 JWT의 `notice:notify` 권한이 필요하고 일반 게스트는 사용할 수 없다. 실제 플랫폼의 scope 발급·매핑 담당은 통합 시 협의한다.

## 5. 공지·목록 데이터

| 필드 | 형식 | 의미 |
|---|---|---|
| id | string | 공지 ID |
| title | string | 제목 |
| category | string | 분류 |
| department | string | 게시 부서 |
| publishedAt | ISO 8601 string | 게시 시각 |
| sourceUrl | string | 개별 공지 원문 URL |
| reason | string 또는 null | 현재 사용자의 추천 이유 |
| tags | string[] | 표시용 태그 |

추천 분류 선택 필드 (**제안, B 미합의**. 설계: `docs/c-notes/02_추천분류표시_설계.md`). 지금 서버는 보내지 않으며, 프론트는 필드가 없으면 기존 목록 그대로 표시한다.

| 필드 | 형식 | 의미 |
|---|---|---|
| bucket | `recommend` \| `review` \| `ineligible` \| `past` 또는 없음 | 주 분류. 숨김 분류(`excluded`·`not_relevant`·`analysis_error`)는 서버가 빼는 안이며, 프론트도 모르는 값은 표시하지 않음 |
| checkItems | string[] 또는 없음 | 확인할 내용·충족하지 못한 조건 문장 |
| deadline | `YYYY-MM-DD` 또는 null | 마감일. `past` 공지에 표시 |
| originalBucket | `recommend` \| `review` \| `ineligible` 또는 없음 | `past`일 때 마감 전 분류. 없으면 목록 맨 아래 '마감된 공지' 묶음에 표시. 필드 이름도 제안 |

화면 확인용 예시 데이터: 주소에 `?scenario=buckets`를 붙이면 맞춤 공지만 서버 대신 예시 데이터(`frontend/src/noticeBuckets.ts`)로 표시한다.

현재 조회 서비스는 예시 공지를 반환한다. 실제 수집·추천 공급의 누락 허용·필드 변환·정렬은 통합 시 확정한다.

공지·알림 목록 데이터:

```json
{ "items": [], "totalCount": 0, "nextCursor": null }
```

현재 전체 조회이며 프론트가 전체·미확인 필터를 처리한다. 미래 페이지네이션을 이미 구현했다고 표시하지 않는다.

## 6. 알림·읽음 데이터

```json
{
  "id": "<알림 UUID>",
  "noticeId": "<공지 ID>",
  "noticeVersion": "<공지 버전>",
  "createdAt": "2026-11-19T00:00:00Z",
  "readAt": null,
  "reason": "<생성 당시 추천 이유>",
  "notice": null
}
```

- notice는 연결 공지가 있으면 5절 객체, 없으면 null. 알림 기록은 유지한다.
- readAt=null은 미확인. 반복 읽음은 최초 읽음 시각을 유지한다.
- 개별 읽음 데이터: `{ "id": "<UUID>", "readAt": "<시각>" }`
- 공지별 읽음 데이터: `{ "updatedCount": 2 }`. 현재 사용자의 같은 공지에 연결된 모든 버전을 처리한다.
- 다른 사용자 또는 없는 개별 알림은 404. 이미 읽은 항목 재처리는 성공이다.
- 쓰기 응답이 유실돼도 서버에 저장됐을 수 있어 재조회로 실제 상태를 확인한다.

## 7. 추천 결과 입력

```json
{
  "user_id": "<공통 사용자 ID>",
  "notice_id": "<공지 ID>",
  "content_version": "<공지 버전>",
  "notify_candidate": true,
  "reason": "<추천 이유>"
}
```

| 필드 | 검증 |
|---|---|
| user_id, notice_id, content_version | 필수·공백만 불가·최대 255자 |
| notify_candidate | 필수 boolean |
| reason | 선택·최대 2,000자 |

| 결과 | HTTP | 데이터 |
|---|---|---|
| CREATED | 201 | status와 새 notificationId |
| DUPLICATE | 200 | status와 기존 notificationId |
| SKIPPED | 200 | status와 null notificationId |

`(user_id, notice_id, notice_version)` 조합을 중복 기준으로 한다. 같은 버전 반복 전달은 기존 알림·당시 이유를 유지하고, 새 버전·후보 true는 별도 알림을 생성한다. 후보 false는 생성만 건너뛰고 기존 알림을 지우지 않는다.

존재 확인 책임·버전 기준·최종 알림 판단·전달 주체·재시도 책임은 팀 협의 사항이다.

## 8. SSE

Bearer와 `Accept: text/event-stream` 헤더를 보낸다. 네이티브 EventSource의 URL 토큰 우회는 사용하지 않는다.

```text
event: notifications-changed
data: changed

```

변경 신호를 받으면 목록을 다시 조회한다. DB 트랜잭션 완료 후의 변경에만 통지한다. 중복·건너뛰기·이미 읽음 무변경·롤백은 변경 통지 대상이 아니다.

연결은 JWT 만료를 넘겨 유지하지 않는다. 클라이언트는 토큰 갱신·재연결을 수행하고 화면을 떠나면 abort한다. UTF-8·청크 경계·CRLF·heartbeat를 처리한다. 현재 SSE는 단일 서버 프로세스 안의 연결이며 다중 인스턴스 중계는 별도 검토한다.

## 9. 오류·Core·제출 상태

| HTTP | 상황 |
|---|---|
| 400 | 입력 검증 실패·잘못된 UUID |
| 401 | Bearer 없음·서명/issuer/audience/만료 검증 실패 |
| 403 | 내부 추천 생성 권한 없음 |
| 404 | 개별 알림 없음 또는 다른 사용자 소유 |
| 500 | 예상하지 못한 서버·DB 오류 |

구체 오류 code·메시지는 구현과 검증 기록을 따른다. 키·토큰·DB 내부 정보를 오류로 노출하지 않는다.

C는 Core를 호출하지 않는다. 추후 필요하면 Backend를 경유하고 URL을 설정으로 주입한다. 지정 CommonResponse 정의와 실제 플랫폼 토큰 공급은 외부 의존 사항이다. 로컬 테스트가 SR 승인·운영 적용 완료를 뜻하지 않는다.
