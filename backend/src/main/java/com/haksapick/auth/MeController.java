package com.haksapick.auth;

import com.haksapick.common.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import java.time.Instant;
import org.springframework.web.bind.annotation.*;

@RestController
public class MeController {
    private final CurrentUser user;
    public MeController(CurrentUser user) { this.user = user; }
    @GetMapping("/api/tools/haksapick/me")
    public Identity current() { return new Identity(user.getId(), user.isGuest(), user.getSessionExpiresAt()); }
    public record Identity(String userId, boolean guest, Instant expiresAt) {}
}
