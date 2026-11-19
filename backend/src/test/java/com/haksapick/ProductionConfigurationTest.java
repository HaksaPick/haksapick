package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;

class ProductionConfigurationTest {
    @TempDir Path directory;
    @Test void defaultLaunchCannotEnableDevelopmentGuestIssuance() {
        RuntimeException failure = assertThrows(RuntimeException.class, () -> {
            try (ConfigurableApplicationContext ignored = new SpringApplicationBuilder(CampusNoticeApplication.class)
                .run("--server.port=0", "--spring.main.banner-mode=off",
                    "--spring.datasource.url=jdbc:sqlite:" + directory.resolve("default-profile.db"),
                    "--CAMPUS_JWT_ISSUER_URI=https://issuer.example.test", "--CAMPUS_JWT_JWK_SET_URI=https://issuer.example.test/jwks")) {}
        });
        assertTrue(causes(failure).contains("ApiResponseAdapter"));
    }
    @Test void productionFailsStartupWithoutPlatformResponseAdapter() {
        RuntimeException failure = assertThrows(RuntimeException.class, () -> {
            try (ConfigurableApplicationContext ignored = new SpringApplicationBuilder(CampusNoticeApplication.class)
                .run("--spring.profiles.active=production", "--server.port=0", "--spring.main.banner-mode=off",
                    "--spring.datasource.url=jdbc:sqlite:" + directory.resolve("adapter-missing.db"),
                    "--CAMPUS_JWT_ISSUER_URI=https://issuer.example.test", "--CAMPUS_JWT_JWK_SET_URI=https://issuer.example.test/jwks")) {}
        });
        assertTrue(causes(failure).contains("ApiResponseAdapter"));
    }
    @Test void productionFailsStartupWithoutIssuerConfigurationEvenWithAdapter() {
        RuntimeException failure = assertThrows(RuntimeException.class, () -> {
            try (ConfigurableApplicationContext ignored = new SpringApplicationBuilder(CampusNoticeApplication.class,
                    ProductionSecurityTest.PlatformAdapter.class)
                .run("--spring.profiles.active=production", "--server.port=0", "--spring.main.banner-mode=off",
                    "--spring.datasource.url=jdbc:sqlite:" + directory.resolve("issuer-missing.db"),
                    "--CAMPUS_JWT_ISSUER_URI=", "--CAMPUS_JWT_JWK_SET_URI=")) {}
        });
        assertTrue(causes(failure).contains("Production requires CAMPUS_JWT_ISSUER_URI"));
    }
    static String causes(Throwable error) {
        StringBuilder result = new StringBuilder();
        while (error != null) { result.append(error.getMessage()); error = error.getCause(); }
        return result.toString();
    }
}
