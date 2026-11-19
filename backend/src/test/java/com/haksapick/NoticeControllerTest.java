package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:build/test-campus-notice.db"
})
@AutoConfigureMockMvc
class NoticeControllerTest {
    @Autowired org.springframework.web.context.WebApplicationContext webContext;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder jwtEncoder;
    @org.junit.jupiter.api.BeforeEach
    void authenticateRequests() {
        mockMvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(webContext)
            .addFilters(webContext.getBean("springSecurityFilterChain", jakarta.servlet.Filter.class))
            .defaultRequest(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/")
                .header("Authorization", "Bearer " + TestTokens.token(jwtEncoder, "student-1", ""))).build();
    }


    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void sqliteFilePreservesCommittedDataAcrossConnections() throws Exception {
        String jdbcUrl;
        try (Connection connection = dataSource.getConnection()) {
            assertEquals("SQLite", connection.getMetaData().getDatabaseProductName());
            jdbcUrl = connection.getMetaData().getURL();
            assertTrue(jdbcUrl.startsWith("jdbc:sqlite:") && !jdbcUrl.contains(":memory:"));
        }

        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS connection_check "
                + "(id TEXT PRIMARY KEY, stored_text TEXT NOT NULL)");
        String recordId = UUID.randomUUID().toString();
        try {
            jdbcTemplate.update("INSERT INTO connection_check (id, stored_text) VALUES (?, ?)",
                    recordId, "saved-in-file");

            try (Connection reopened = DriverManager.getConnection(jdbcUrl);
                 PreparedStatement query = reopened.prepareStatement(
                         "SELECT stored_text FROM connection_check WHERE id = ?")) {
                query.setString(1, recordId);
                try (ResultSet rows = query.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals("saved-in-file", rows.getString("stored_text"));
                }
            }
        } finally {
            jdbcTemplate.update("DELETE FROM connection_check WHERE id = ?", recordId);
        }
    }

    @Test
    void returnsExampleNoticesAsJson() throws Exception {
        mockMvc.perform(get("/api/tools/haksapick/me/notices"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value("notice-1"))
                .andExpect(jsonPath("$.data.items[0].title")
                        .value("2026학년도 동계방학 국가근로장학생 신청 안내"))
                .andExpect(jsonPath("$.data.items[0].tags[0]").value("장학금"))
                .andExpect(jsonPath("$.data.items[1].id").value("notice-2"))
                .andExpect(jsonPath("$.data.totalCount").value(2))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
    }
}
