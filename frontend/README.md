# HaksaPick Frontend

Node.js 22.x LTS / npm. React18·TypeScript5.7·Vite6·Tailwind4. 기존 단순 화면을 유지하며 새 디자인 시안을 적용하지 않았다.

이 폴더에서 실행한다.

```text
npm ci
npm run dev -- --host 127.0.0.1
npm run typecheck
npm test
npm run lint
npm run build
```

개발 API는 `/api/tools/haksapick`이고 `/api` 프록시로 Backend에 접근한다. dev 부트스트랩만 연결 쿠키를 사용하고 일반 API와 fetch SSE는 메모리의 JWT를 Bearer 헤더로 전달한다.

프로덕션 main 실행 전 `window.haksapickHost.tokenProvider`, `responseAdapter`, `subscribeAuthChange`가 필요하다. 인터페이스는 src/types.ts와 상위 README를 따른다. 호스트는 토큰 공급 상태를 먼저 바꾸고 로그아웃·계정 변경을 즉시 통지한다. 구독은 해제 함수를 반환한다. 미연결이면 명시적으로 안내하고 개발 발급기로 대체하지 않는다. 지정 CommonResponse는 정의 수령·어댑터 연결 대기다.

개발·배포 기본 화면 주소는 `/tools/haksapick/`다. Vite의 자산 base도 이 경로를 따른다. 개발 프록시 대상을 바꿀 때만 `CAMPUS_BACKEND_URL`을 사용한다.

토큰·비밀값을 VITE 변수나 localStorage에 넣지 않는다. 실제 LLM·수집·추천 연결은 포함하지 않는다. 빌드·설치 결과는 상위 TEST_RESULT.md에 기록한다.
