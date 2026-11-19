package com.haksapick.common;

import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.sql.init.SqlDataSourceScriptDatabaseInitializer;
import org.springframework.boot.autoconfigure.sql.init.SqlInitializationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class DatabaseInitialization {

    @Bean
    public SqlDataSourceScriptDatabaseInitializer dataSourceScriptDatabaseInitializer(
            DataSource dataSource, SqlInitializationProperties properties) {
        return new SqlDataSourceScriptDatabaseInitializer(dataSource, properties) {
            @Override
            public boolean initializeDatabase() {
                boolean initialized = super.initializeDatabase();
                if (initialized) addReasonColumnIfMissing(dataSource);
                return initialized;
            }
        };
    }

    private void addReasonColumnIfMissing(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            // 컬럼 확인과 추가를 같은 쓰기 트랜잭션에서 처리한다.
            statement.execute("BEGIN IMMEDIATE");
            try {
                boolean hasReason = false;
                try (ResultSet columns = statement.executeQuery("PRAGMA table_info(notifications)")) {
                    while (columns.next()) {
                        if ("reason".equalsIgnoreCase(columns.getString("name"))) {
                            hasReason = true;
                            break;
                        }
                    }
                }
                if (!hasReason) statement.execute("ALTER TABLE notifications ADD COLUMN reason VARCHAR(2000)");
                statement.execute("COMMIT");
            } catch (SQLException failure) {
                try {
                    statement.execute("ROLLBACK");
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        } catch (SQLException failure) {
            throw new IllegalStateException("알림 DB의 추천 이유 컬럼을 준비하지 못했어요.", failure);
        }
    }
}
