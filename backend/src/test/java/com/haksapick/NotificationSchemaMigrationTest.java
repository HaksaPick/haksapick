package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Path;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

class NotificationSchemaMigrationTest {

    @TempDir
    Path directory;

    @Test
    void upgradesLegacyDatabaseAndPreservesHistoryOnRepeatedStartup() throws Exception {
        String url = "jdbc:sqlite:" + directory.resolve("legacy.db");
        try (var connection = DriverManager.getConnection(url); var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE notifications (
                        id VARCHAR(36) NOT NULL PRIMARY KEY,
                        user_id VARCHAR(255) NOT NULL,
                        notice_id VARCHAR(255) NOT NULL,
                        notice_version VARCHAR(255) NOT NULL,
                        created_at TIMESTAMP NOT NULL,
                        read_at TIMESTAMP,
                        UNIQUE(user_id, notice_id, notice_version)
                    )
                    """);
            statement.execute("""
                    INSERT INTO notifications VALUES (
                        '00000000-0000-0000-0000-000000000001', 'legacy-user', 'notice-1', 'v1',
                        1794888000000, 1794888001000
                    )
                    """);
        }
        String guestToken;
        String guestId;
        String oldAccessToken;
        try (ConfigurableApplicationContext context = start(url)) {
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class));
            assertNull(jdbc.queryForObject("SELECT reason FROM notifications", String.class));
            jdbc.update("UPDATE notifications SET reason = ?", "이전 알림의 보존할 이유");
            var guest = context.getBean(GuestSessionService.class).create();
            guestToken = guest.token();
            guestId = guest.session().getUserId();
            oldAccessToken = context.getBean(DevJwtTokens.class).issue(guest.session()).accessToken();
        }
        try (ConfigurableApplicationContext context = start(url)) {
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            assertEquals("이전 알림의 보존할 이유", jdbc.queryForObject("SELECT reason FROM notifications", String.class));
            assertEquals(1794888000000L, jdbc.queryForObject("SELECT created_at FROM notifications", Long.class));
            assertEquals(1794888001000L, jdbc.queryForObject("SELECT read_at FROM notifications", Long.class));
            GuestSession restored = context.getBean(GuestSessionService.class).find(guestToken).orElseThrow();
            assertEquals(guestId, restored.getUserId());
            var decoder = context.getBean(org.springframework.security.oauth2.jwt.JwtDecoder.class);
            org.junit.jupiter.api.Assertions.assertThrows(org.springframework.security.oauth2.jwt.JwtException.class,
                () -> decoder.decode(oldAccessToken));
            var renewed = context.getBean(DevJwtTokens.class).issue(restored);
            assertEquals(guestId, decoder.decode(renewed.accessToken()).getSubject());
        }
    }

    private ConfigurableApplicationContext start(String url) {
        return new SpringApplicationBuilder(CampusNoticeApplication.class).run(
                "--server.port=0", "--spring.profiles.active=dev",
                "--spring.main.banner-mode=off", "--spring.datasource.url=" + url);
    }
}
