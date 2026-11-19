package com.haksapick.auth;

import com.haksapick.common.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuestSessionRepository extends JpaRepository<GuestSession, String> {
    Optional<GuestSession> findByTokenHashAndExpiresAtAfter(String tokenHash, Instant now);
}
