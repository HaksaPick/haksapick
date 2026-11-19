# HaksaPick Backend

Java17 / Spring Boot3.3.10 / Gradle / SQLite / JWT resource server.

Windows:

```powershell
.\gradlew.bat bootRun --args='--spring.profiles.active=dev --server.address=127.0.0.1'
.\gradlew.bat clean test build
```

macOS/Linux는 `./gradlew`를 사용한다. DB 기본 위치는 실행 디렉터리이며 기존 DB를 지우지 않는다.

기본 프로필은 production이다. 별도 dev 지정 없이 실행하면 플랫폼 JWT 설정·응답 어댑터가 필요하다. dev 프로필만 로컬 게스트 JWT를 발급한다. 일반 API는 dev에서도 Bearer 없이 접근할 수 없다.

운영 연결에는 issuer/JWK/audience 설정과 `ApiResponseAdapter` 빈이 필요하다. 지정 CommonResponse 정의가 아직 없어 dev 어댑터를 운영 기본값으로 사용하지 않는다. 외부 응답 원본을 받은 뒤 success/error 메서드가 해당 원본 객체를 반환하게 등록한다.

내부 추천 생성은 JWT `notice:notify` 권한을 요구한다. SSE 성공은 text/event-stream이며 토큰 만료 시 연결을 종료한다. 환경변수명·API·실제 검증 결과는 상위 ENV.template.md/API_SPEC.md/TEST_RESULT.md를 따른다.
