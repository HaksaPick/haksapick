# 개발 가이드 전환 검증 결과

기준일 2026-11-19 · v0.2.0 · 로컬 검증 결과

| 항목 | 현재 확인 |
|---|---|
| Frontend npm ci/typecheck/lint/test/build | 모두 통과, 테스트 59개·실패 0 |
| Backend clean test build | 통과, 테스트 64개·실패/오류 0, native exit 0 |
| 소스 패키징 도구 회귀 테스트 | 4개 통과. SQLite sidecar·JWK·npmrc·중첩 ZIP·빌드 JAR 제외 및 wrapper 권한 확인 |
| 실제 HTTP | 게스트 부트스트랩, Bearer·쿠키 단독401, 잘못된 토큰401, 일반 게스트 내부 생성403, 타인 읽음404, 공지 버전별 일괄 읽음·타인 분리 확인 |
| 실제 SSE | Bearer 연결·커밋 후 변경 신호 수신. 단위/HTTP 테스트에서 토큰 만료 종료·만료 후 이벤트 차단 확인 |
| 실제 브라우저 | 운영 빌드에 명시적 테스트용 호스트 어댑터를 연결해 사용자 A/B 분리·로그아웃·지연된 A 응답 차단·B 재접속·390px 표시 확인 |
| 소스 ZIP | tools/package_submission.py로 생성·무결성 확인. 실제 SR 제출 아님 |
| 플랫폼 지정 CommonResponse | 원본 미제공·어댑터 연결 대기 |
| 실제 플랫폼 JWT·Core·추천 연결 | 외부 통합 범위, 로컬 검증과 구분 |

가이드의 적용 가능한 코드·제출물 항목과 외부 통합·SR 승인을 구분한다. 운영 서비스 검증 완료를 의미하지 않는다.

## 추천 분류 예시 화면 (2026-11-24, 브랜치 `feature/notice-buckets`)

| 항목 | 결과 |
|---|---|
| Frontend typecheck/lint/test/build | 모두 통과, 테스트 67개·실패 0 (변경 전 60개 + 추가 7개. 위 표의 59개는 11-19 기준) |
| 실제 브라우저 `?scenario=buckets` | 분류 탭(추천·확인 필요·자격 미충족)과 건수, 탭 전환, 확인 항목, '지난 공지 포함' 체크 시 원래 분류 탭에 '마감' 표시와 마감일, 원래 분류 없는 마감 공지의 맨 아래 묶음, 숨김 분류 미표시, 390px 가로 넘침 없음 확인 |
| 실제 브라우저 시나리오 없음 | 탭 없이 기존 목록 그대로 표시 확인 |
| Backend | 변경 없음. 이번에 실행하지 않음 |
| 관찰 | 새 SQLite 파일로 dev 서버를 시작한 직후 첫 게스트 발급 요청이 `SQLITE_BUSY`로 500을 한 번 반환했고, 새로고침 후 정상. 이번 변경과 무관(프론트만 변경). 재현 조건 미확인 |

분류 값과 `originalBucket` 필드는 B와 합의 전인 제안이며, 예시 데이터로만 확인했다.

## 실행 명령·환경

- Windows, Node.js22.14.0, Java17(Corretto), Chromium 기반 headless 브라우저
- frontend/: npm ci, npm run typecheck, npm test, npm run lint, npm run build
- backend/: gradlew.bat clean test build
- 프로젝트 루트: python -m unittest discover -s tools -p test_package_submission.py -v
- 테스트용 Backend는 별도 포트·별도 SQLite 파일을 사용했다. 기존 사용자 DB에 테스트 데이터를 넣지 않았다.

## 검토 후 회귀 보완

- 유효한 이전 토큰이 남아 있어도 새 사용자로 전환된 첫 쓰기 요청을 재사용하지 않음
- 호스트 로그아웃·계정 전환 통지 시 이전 목록·SSE·요청 세대를 즉시 무효화
- 지연된 이전 사용자 응답이 로그아웃 후 화면에 복구되지 않음
- aud/exp/sub 누락 JWT를 정상적인401 어댑터 응답으로 차단
- 서블릿 타임아웃 콜백 전이라도 만료 시각 이후 새 SSE 이벤트를 보내지 않음
- Vite 자산 base를 희망 화면 하위 경로 /tools/haksapick/에 맞춤

위 경우는 실패를 재현한 회귀 테스트 또는 브라우저 스모크 후 수정하고 전체 관련 테스트를 다시 통과했다.

## 검증 범위의 한계

브라우저는 실제 플랫폼 SDK 대신 명시적 테스트용 tokenProvider·responseAdapter·사용자 변경 구독을 주입했고, Backend는 dev 발급 JWT를 사용했다. 별도의 운영 프로필 테스트에서는 외부 공개 JWK 검증과 사용자 제공 응답 어댑터, 필수 구성 누락 시 시작 거부를 확인했다. 실제 플랫폼 CommonResponse 승인·실제 JWT 환경 연결·모바일 실기기·다중 서버 SSE·수집/추천/LLM 통합은 이 결과에 포함하지 않는다.

## 화면설계 v0.1 적용 검증 (2026-11-19)

- Frontend typecheck/lint/build 통과, 테스트 67개·실패 0 (표시 규칙 `display.test.ts` 8개 추가)
- 실제 dev Backend(별도 포트·별도 SQLite)와 Vite에 Chrome headless로 25개 항목 확인: 빈 해시→알림, 미확인 배지·필터 해시·새로고침 유지, 개별 읽음, 공지 원문 열기 시 v1·v2 일괄 읽음, 메뉴 이동·제목 포커스·뒤로가기, 미확인 0건 빈 상태, 390/320px 가로 넘침 없음, 조회 실패 시 배지 숨김·건수 ‘—’
- 스크립트·스크린샷: `../../.checks/screen_apply_20261119/`
- 미적용: P-03 대화·조건 적용, 수정 공지 라벨, 미확인 필터에서 읽은 행이 빠질 때 다음 행으로 포커스 이동

## 구조 정리 검증 (2026-11-19)

- 프론트: `App.tsx`를 `pages/`(화면별)·`components/common.tsx`로 분리, 예시 데이터(`data.ts`)·localStorage 읽음 모드 제거. typecheck/lint/build 통과, 테스트 60개·실패 0 (제거한 예시 모드 전용 테스트 9개 삭제, 시나리오 테스트 2개로 대체)
- 백엔드: `notice/`·`notification/`·`auth/`·`common/` 하위 패키지로 이동. clean test build 통과, 테스트 64개·실패/오류 0
- 실제 dev Backend+Vite+Chrome 25개 화면 항목 재확인 통과
