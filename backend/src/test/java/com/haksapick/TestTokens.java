package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jwt.*;

final class TestTokens {
    static String token(JwtEncoder encoder, String subject, String scope) {
        return token(encoder, subject, scope, "urn:haksapick:local-dev", "haksapick", Instant.now().plusSeconds(600));
    }
    static String token(JwtEncoder encoder, String subject, String scope, String issuer, String audience, Instant expiry) {
        var claims = JwtClaimsSet.builder().issuer(issuer).subject(subject).audience(List.of(audience))
            .issuedAt(expiry.minusSeconds(600)).expiresAt(expiry).claim("scope", scope).build();
        return encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }
}
