package com.haksapick.auth;

import com.haksapick.common.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("dev")
public class GuestSessionController {
    static final String COOKIE_NAME = "haksapick_guest";
    private final GuestSessionService sessions;
    private final DevJwtTokens tokens;
    public GuestSessionController(GuestSessionService sessions, DevJwtTokens tokens) {
        this.sessions = sessions; this.tokens = tokens;
    }
    @PostMapping("/api/tools/haksapick/dev/guest-sessions")
    public ResponseEntity<GuestResponse> create(HttpServletRequest request) {
        String credential = null;
        if (request.getCookies() != null) for (Cookie cookie : request.getCookies()) {
            if (COOKIE_NAME.equals(cookie.getName())) credential = cookie.getValue();
        }
        GuestSession session = sessions.find(credential).orElse(null);
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl("no-store");
        if (session == null) {
            GuestSessionService.IssuedSession issued = sessions.create();
            session = issued.session();
            headers.add(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE_NAME, issued.token())
                .httpOnly(true).secure(request.isSecure()).sameSite("Lax").path("/api")
                .maxAge(GuestSessionService.LIFETIME).build().toString());
        }
        DevJwtTokens.Token token = tokens.issue(session);
        return ResponseEntity.ok().headers(headers).body(new GuestResponse(
            token.accessToken(), session.getUserId(), true, token.expiresAt()));
    }
    public record GuestResponse(String accessToken, String userId, boolean guest, Instant expiresAt) {}
}
