# 환경변수 목록

기준일: 2026-11-19. 변수명·용도만 기재한다. 실제 토큰·서명키·접속 정보는 이 파일이나 제출 ZIP에 넣지 않는다.

| 변수 | 대상 | 용도·형식 |
|---|---|---|
| `CAMPUS_DB_URL` | Backend | SQLite JDBC URL. 로컬 기본은 실행 폴더의 `campus-notice.db`; DB 파일은 제출하지 않음 |
| `CAMPUS_BACKEND_URL` | Frontend 개발/미리보기 서버 | `/api` 프록시 대상. 기본 `http://localhost:8080`. 브라우저용 비밀값이 아니며 실제 운영 Gateway 설정과 구분 |
| `CAMPUS_JWT_ISSUER_URI` | Backend / 비개발 | 신뢰하는 플랫폼 JWT 발급자 URI. 실제 배포 환경에서 설정 |
| `CAMPUS_JWT_JWK_SET_URI` | Backend / 비개발 | JWT 서명 검증용 공개 JWK Set URI. 발급자와 함께 설정 |
| `CAMPUS_JWT_AUDIENCE` | Backend | 검증할 audience. 로컬 기본 `haksapick`; 실제 플랫폼과 합의 |
| `CAMPUS_DEV_JWT_TTL_SECONDS` | Backend / dev | 로컬 개발용 access token 유효기간. 기본 600초, 게스트 연결 만료보다 길게 발급하지 않음 |

개발 프로필은 실행 인수 `--spring.profiles.active=dev`로 명시한다. 운영 프로필에서 개발용 게스트 토큰 발급기를 사용하지 않는다.

Frontend의 `VITE_` 변수는 빌드 결과에 공개될 수 있다. 비밀값·서명키·서버용 토큰을 넣지 않는다. 플랫폼 access token은 런타임 공급 어댑터로 전달하며 `localStorage`에 보관하지 않는다.

플랫폼 CommonResponse 클래스·필드 정의는 환경변수만으로 해결되지 않는다. 제공받은 원본 규격에 맞춘 Backend 응답 어댑터와 Frontend 응답 해석 어댑터를 연결해야 한다. 현재 해당 정의는 제공되지 않았다.

기존 `CAMPUS_INTERNAL_API_KEY`와 브라우저 `X-CSRF-Token`은 새 Bearer API 계약에서 사용하지 않는다. 내부 추천 전달은 적절한 권한을 가진 서비스 JWT를 사용한다.
