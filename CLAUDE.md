# HaksaPick C 작업 규칙

공지 조회·사이트 내부 알림·읽음·알림 기록(C 담당). 상세 계약은 `API_SPEC.md`, 실행법은 `README.md`.

## 확인 명령 (수정 후 반드시 통과)
- 프론트 `frontend/`: `npm run typecheck` · `npm run lint` · `npm test` · `npm run build`
- 백엔드 `backend/`: `gradlew.bat clean test build` (macOS/Linux `./gradlew`)
- 로컬 실행: 백엔드 `gradlew.bat bootRun --args='--spring.profiles.active=dev'`, 프론트 `npm run dev` → `/tools/haksapick/`

## 구조
- 프론트 `frontend/src/`
  - `App.tsx`: 앱 셸. 세션·데이터 조회·SSE·해시 라우팅 소유 → 페이지에 props 전달
  - `pages/`: 화면별 파일(알림·맞춤 공지·관심 조건). **새 화면은 여기에 파일 추가 + `App.tsx`의 `PAGES`와 분기에 등록**
  - `components/common.tsx`: 공통 조각(제목, 로딩/오류, 빈 상태, 관심 조건 요약)과 `PageProps`
  - `display.ts`: 날짜·원문 URL·해시·배지 규칙(화면설계서 3·8절)
  - `noticeService.ts`(API 호출), `noticeActions.ts`(조회·읽음 흐름), `guestSession.ts`(토큰), `notificationEvents.ts`(SSE)
- 백엔드 `backend/src/main/java/com/haksapick/`
  - `notice/` 공지 조회 · `notification/` 알림 생성·조회·읽음·SSE · `auth/` JWT·현재 사용자·dev 게스트 · `common/` 응답 외피·DB 초기화
  - **새 기능은 새 하위 패키지로** (예: `preference/`). 테스트는 `src/test/java/com/haksapick/`

## 프론트 규칙
- API 호출은 **`session.request`로만** (Bearer 토큰을 붙임). `fetch` 직접 호출 금지 → 401
- 응답 해석은 `readResponse` + `responseAdapter` 사용. `{data}` 형식을 직접 가정하지 않음(플랫폼 규격 미정)
- 실시간 알림은 `notificationEvents.ts`. `EventSource`·URL에 토큰 넣기 금지
- 읽음 결과는 서버 재조회로 확정. 응답이 없어도 성공/실패를 단정하지 않음
- 사용자 전환 시 이전 사용자 데이터 제거(`App.tsx`의 `clearUserState`) 유지
- 토큰을 `localStorage`에 저장하지 않음. `VITE_` 변수에 비밀값 금지
- 스타일은 `styles.css`의 `--hw-*` 변수와 `hw-*` 클래스. 기준은 화면설계 v0.1(`../../outputs/screen_design_20261118/`)

## 백엔드 규칙
- 경로는 `/api/tools/haksapick/` 아래. `/internal/**`은 `notice:notify` 권한 필요(SecurityConfiguration)
- 현재 사용자는 **`CurrentUser.getId()`로만**. 요청 파라미터로 userId를 받아 소유자를 바꾸지 않음
- 컨트롤러는 데이터 객체만 반환. **`{data: ...}`로 직접 감싸지 않음** (`common/ApiResponses`가 자동 처리)
- 오류는 `ResponseStatusException` 등으로 던지면 공통 형식으로 변환됨
- **새 테이블·열은 `src/main/resources/schema.sql`에 추가** (`ddl-auto=validate`라 엔티티만 만들면 서버가 안 뜸). 기존 DB 호환 필요하면 `DatabaseInitialization` 참고
- 변경 알림이 필요하면 커밋 후 `NotificationEvents.Changed` 이벤트 발행

## 건드리기 전에 담당자와 상의
- `auth/SecurityConfiguration`, `notification/NotificationEvents`, `frontend/src/noticeActions.ts`, `guestSession.ts`
- API 경로·응답 필드 변경(다른 담당과 계약). 변경 시 `API_SPEC.md` 함께 수정

## 아직 미정(임의로 확정하지 말 것)
- 플랫폼 CommonResponse·JWT 설정, 공통 사용자 ID·공지 버전 기준, 추천 전달 주체, 관심 조건 API
