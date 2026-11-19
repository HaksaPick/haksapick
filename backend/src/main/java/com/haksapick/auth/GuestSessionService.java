package com.haksapick.auth;

import com.haksapick.common.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GuestSessionService {
    public static final Duration LIFETIME = Duration.ofDays(30);
    private final SecureRandom random = new SecureRandom();
    private final GuestSessionRepository repository;

    public GuestSessionService(GuestSessionRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Optional<GuestSession> find(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) return Optional.empty();
        return repository.findByTokenHashAndExpiresAtAfter(hash(token), Instant.now());
    }

    @Transactional
    public IssuedSession create() {
        String token = randomToken();
        GuestSession session = new GuestSession(hash(token), UUID.randomUUID().toString(), randomToken(),
                Instant.now().plus(LIFETIME).truncatedTo(ChronoUnit.MILLIS));
        repository.saveAndFlush(session);
        return new IssuedSession(token, session);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256을 사용할 수 없어요.", failure);
        }
    }

    public record IssuedSession(String token, GuestSession session) {}
}
