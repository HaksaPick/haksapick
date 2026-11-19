package com.haksapick.auth;

import com.haksapick.common.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import java.time.Instant;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {
    private Jwt token() {
        return (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
    public String getId() { return token().getSubject(); }
    public Instant getSessionExpiresAt() { return token().getExpiresAt(); }
    public boolean isGuest() { return Boolean.TRUE.equals(token().getClaim("guest")); }
}
