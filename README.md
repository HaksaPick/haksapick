# HaksaPick 공지 조회·알림

버전 0.2.0 · 개발 가이드 전환 기준 2026-11-19

학교 공지 표시와 사용자별 알림 생성·조회·읽음·기록을 제공한다. 공지 조회는 예시 데이터이며 알림·읽음은 SQLite에 저장한다. 수집·추천·LLM은 다른 담당과 연동할 기능이다.

## 구성

| 축 | 기술 |
|---|---|
| Frontend | React 18, TypeScript 5.7, Vite 6, Tailwind 4, npm |
| Backend | Java 17, Spring Boot 3.3.10, Gradle, JPA, SQLite, JWT Bearer |
| Core | 포함하지 않음. Frontend의 직접 Core 호출 없음 |

프론트 실행 위치는 기존 루트에서 `frontend/`로 바뀌었다. 화면설계 v0.1의 P-01 알림·P-02 맞춤 공지·공통 헤더/메뉴·색상(밝음/어두움)·반응형 배치를 2026-11-19에 실제 프론트에 적용했다. P-03 관심 조건은 개인화 담당 연동 전이라 설계서 11절 기본안대로 ‘준비 중’ 안내만 표시한다.

**지정 CommonResponse 정의는 아직 제공받지 않았다.** dev의 임시 응답은 플랫폼 최종 규격이 아니다. 비개발 환경은 플랫폼 JWT 설정과 응답 어댑터가 없으면 시작하지 않는다. [가이드 적용 현황](docs/개발가이드_적용현황.md)에 외부 연동 대기를 구분한다.

## 로컬 실행

Node.js 22.x LTS와 Java 17을 사용한다. 프로젝트 루트에서 시작한다.

Frontend:

```powershell
Set-Location frontend
npm ci
npm run dev -- --host 127.0.0.1
```

별도 터미널의 Backend:

```powershell
Set-Location backend
.\gradlew.bat bootRun --args='--spring.profiles.active=dev --server.address=127.0.0.1'
```

macOS/Linux에서는 `./gradlew`를 사용한다. `/api`는 Vite 프록시를 거쳐 로컬 Spring에 연결된다.

개발에서는 로그인 없이 게스트 JWT를 발급한다. HttpOnly 쿠키는 같은 개발 게스트를 다시 찾는 연결 자격증명이며 일반 API 인증 수단이 아니다. 일반 요청은 메모리의 JWT를 `Authorization: Bearer`로 보낸다. 기본 access token은 600초, 게스트 연결은 30일이다. 서버 재시작으로 개발 서명키가 바뀌어도 기존 쿠키로 같은 게스트의 새 토큰을 받을 수 있다. 쿠키 삭제·만료 후 기록 복구는 별도 협의 사항이다.

## 빌드·검증

Frontend 폴더:

```powershell
npm ci
npm run typecheck
npm test
npm run lint
npm run build
```

Backend 폴더:

```powershell
.\gradlew.bat clean test build
```

실제 실행 결과는 [TEST_RESULT.md](TEST_RESULT.md)에 기록한다. 시안 검증과 실제 코드의 인증·서버 테스트를 구분한다.

## API·플랫폼 연동

- 희망 API basePath: `/api/tools/haksapick`
- 희망 화면 경로: `/tools/haksapick` — 실제 제품 메뉴·라우터는 검토 후 확정
- 사용자 API는 검증된 JWT의 `sub`로 소유자를 구분
- 내부 추천 생성은 서비스 JWT의 `notice:notify` 권한 필요. 일반 게스트에는 없음
- SSE는 Bearer 헤더를 보낼 수 있는 fetch 스트림으로 수신. URL에 토큰을 넣지 않음
- 요청·응답·실패·SSE의 상세 계약: [API_SPEC.md](API_SPEC.md)

비개발 환경에는 플랫폼 issuer·공개 JWK URL·audience와 원본 CommonResponse에 맞춘 Backend 어댑터를 설정한다. Frontend는 main 모듈 실행 전에 아래 런타임 공급자를 연결한다.

```typescript
window.haksapickHost = {
  tokenProvider: async ({ forceRefresh }) => {
    // 플랫폼 인증 기능에서 실제 access token을 가져와 반환
    // forceRefresh=true이면 플랫폼의 갱신 절차 사용
    throw new Error('플랫폼 토큰 공급자를 연결해야 합니다.');
  },
  subscribeAuthChange(listener: () => void): () => void {
    // 로그아웃·계정 변경을 구독하고 해제 함수를 반환
    throw new Error('플랫폼 사용자 변경 구독을 연결해야 합니다.');
  },
  responseAdapter: {
    unwrap(body: unknown): unknown {
      // 제공받은 CommonResponse의 성공 데이터를 반환
      throw new Error('지정 응답 규격을 연결해야 합니다.');
    },
    error(body: unknown, fallback: string): Error {
      // 제공받은 예외 응답에서 사용자용 메시지를 추출
      return new Error(fallback);
    },
  },
};
```

위 코드는 연결 위치를 설명하는 템플릿이고 실제 플랫폼 SDK 구현은 아니다. 운영에서 개발용 게스트 발급기로 대신하지 않는다. JWT를 사용하기 위해 별도 회원가입·비밀번호 화면을 추가하지 않았다.

## 환경·외부 의존성

호스트는 main 실행 전에 안정적인 공급자·구독 객체를 연결한다. 토큰 공급 상태를 먼저 바꾼 뒤 로그아웃·계정 전환을 즉시 통지해야 이전 목록·SSE를 제거할 수 있다. 토큰 실값을 갱신하기 위해 전체 호스트 객체를 무통지 교체하지 않는다.

개발·배포 화면의 기본 주소는 `/tools/haksapick/`이고 Vite 자산 base와 일치한다. 개발 프록시의 다른 Backend 주소는 `CAMPUS_BACKEND_URL`로 설정한다.

[ENV.template.md](ENV.template.md)에 변수명·용도를 기재한다. 실제 토큰·서명키·DB·접속 정보는 제출하지 않는다. `VITE_` 변수는 공개 빌드 결과에 포함될 수 있으므로 비밀값을 넣지 않는다.

- SQLite: 별도 서버 없이 파일 저장. 팀 통합 DB는 별도 합의
- 플랫폼: JWT 검증용 공개 JWK와 지정 CommonResponse 필요
- 수집·추천·Core: 실제 연결 포함하지 않음
- 원문: 실제 연결 시 수집한 개별 학교 공지 주소 사용

## 제출 번들

[tool-manifest.json](tool-manifest.json), README, API_SPEC를 포함한다. Python 3.11 이상이 있다면 프로젝트 루트에서 소스 전용 ZIP을 만들 수 있다. 이 도구는 제출 보조이며 Core 축의 기능이 아니다.

```powershell
python tools/package_submission.py ..\..\outputs\guide_alignment_20261119\haksapick-c-source.zip
```

`node_modules`, `dist`, `build`, `.gradle`, `.env`, DB·키 파일은 제외한다. Gradle wrapper와 npm lock으로 재현한다. ZIP 생성은 SR 등록·업로드·운영 적용을 하지 않는다. 플랫폼 응답 정의와 최종 SR 검토는 외부 의존 사항이다.

## 문서

- [CLAUDE.md](CLAUDE.md): 작업 규칙·폴더 구조·주의할 파일 (사람·AI 공통, 작업 전 먼저 읽기)
- [API_SPEC.md](API_SPEC.md): 경로·인증·요청/응답·스트림
- [docs/C_기능_API_명세.md](docs/C_기능_API_명세.md): 담당·데이터·동작·협의
- [docs/C_요구사항_초안.md](docs/C_요구사항_초안.md): 현재 요구사항·완료 기준
- [docs/개발가이드_적용현황.md](docs/개발가이드_적용현황.md): 조항별 적용·외부 조건
