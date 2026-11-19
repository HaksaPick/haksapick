package com.haksapick.notification;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;


import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@EnableScheduling
public class NotificationEvents {

    private record Connection(SseEmitter emitter, Instant expiresAt) {}
    private final ConcurrentHashMap<String, Set<Connection>> connections = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String userId) {
        return subscribe(userId, null);
    }

    public SseEmitter subscribe(String userId, Instant expiresAt) {
        long timeout = expiresAt == null ? 0L : Math.max(1L, Duration.between(Instant.now(), expiresAt).toMillis());
        SseEmitter emitter = new SseEmitter(timeout);
        Connection connection = new Connection(emitter, expiresAt);
        connections.compute(userId, (id, existing) -> {
            Set<Connection> active = existing == null ? ConcurrentHashMap.newKeySet() : existing;
            active.add(connection);
            return active;
        });
        Runnable remove = () -> remove(userId, connection);
        emitter.onCompletion(remove);
        emitter.onTimeout(() -> {
            remove.run();
            emitter.complete();
        });
        emitter.onError(error -> remove.run());
        send(userId, connection, SseEmitter.event().name("connected").data("connected"));
        return emitter;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void notificationChanged(Changed event) {
        Set<Connection> active = connections.get(event.userId());
        if (active != null) {
            for (Connection connection : active) {
                send(event.userId(), connection, SseEmitter.event().name("notifications-changed").data("changed"));
            }
        }
    }

    @Scheduled(fixedDelay = 25_000)
    public void heartbeat() {
        connections.forEach((userId, active) -> {
            for (Connection connection : active) send(userId, connection, SseEmitter.event().comment("keepalive"));
        });
    }

    private void send(String userId, Connection connection, SseEmitter.SseEventBuilder event) {
        SseEmitter emitter = connection.emitter();
        if (connection.expiresAt() != null && !Instant.now().isBefore(connection.expiresAt())) {
            remove(userId, connection);
            emitter.complete();
            return;
        }
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException error) {
            remove(userId, connection);
            emitter.completeWithError(error);
        }
    }

    private void remove(String userId, Connection connection) {
        connections.computeIfPresent(userId, (id, active) -> {
            active.remove(connection);
            return active.isEmpty() ? null : active;
        });
    }

    public record Changed(String userId) {}
}
