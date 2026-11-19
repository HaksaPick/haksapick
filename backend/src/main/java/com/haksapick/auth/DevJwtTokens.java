package com.haksapick.auth;

import com.haksapick.common.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class DevJwtTokens {
    private final JwtEncoder encoder;
    private final String issuer;
    private final String audience;
    private final long ttl;
    public DevJwtTokens(JwtEncoder encoder, @Value("${app.jwt.issuer}") String issuer,
            @Value("${app.jwt.audience}") String audience, @Value("${app.dev.jwt-ttl-seconds:600}") long ttl) {
        this.encoder = encoder; this.issuer = issuer; this.audience = audience;
        if (ttl < 1 || ttl > 600) throw new IllegalArgumentException("Development JWT TTL must be 1..600 seconds");
        this.ttl = ttl;
    }
    public Token issue(GuestSession session) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ttl).isBefore(session.getExpiresAt())
            ? now.plusSeconds(ttl) : session.getExpiresAt();
        expiresAt = expiresAt.truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        // Guests never receive a scope claim.
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(session.getUserId())
            .audience(List.of(audience)).issuedAt(now).expiresAt(expiresAt).claim("guest", true).build();
        String value = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        return new Token(value, expiresAt);
    }
    public record Token(String accessToken, Instant expiresAt) {}
}
