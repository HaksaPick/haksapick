package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:build/test-production-jwt.db")
@ActiveProfiles("production")
@AutoConfigureMockMvc
@Import(ProductionSecurityTest.PlatformAdapter.class)
class ProductionSecurityTest {
    static final String ISSUER = "https://integration.example.test/issuer";
    static final String BASE = "/api/tools/haksapick";
    static final RSAKey KEY;
    static final JwtEncoder ENCODER;
    static final HttpServer JWKS;
    static {
        try {
            KEY = new RSAKeyGenerator(2048).keyID("test-platform-key").generate();
            ENCODER = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(KEY)));
            JWKS = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            JWKS.createContext("/jwks", exchange -> {
                byte[] bytes = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (var stream = exchange.getResponseBody()) { stream.write(bytes); }
            });
            JWKS.start();
        } catch (Exception failure) { throw new ExceptionInInitializerError(failure); }
    }
    @DynamicPropertySource static void issuerProperties(DynamicPropertyRegistry properties) {
        properties.add("CAMPUS_JWT_ISSUER_URI", () -> ISSUER);
        properties.add("CAMPUS_JWT_JWK_SET_URI", () -> "http://127.0.0.1:" + JWKS.getAddress().getPort() + "/jwks");
    }
    @AfterAll static void stopOwnedServer() { JWKS.stop(0); }
    @Autowired MockMvc mvc;
    @Autowired org.springframework.context.ApplicationContext context;
    @Autowired NotificationRepository notifications;
    @BeforeEach void clear() { notifications.deleteAll(); }
    @Test void externalJwksSubjectDrivesIdentityAndSuppliedAdapterControlsSuccessAndError() throws Exception {
        mvc.perform(get(BASE + "/me").header("Authorization", "Bearer " + token("platform-student", "")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.externalData.userId").value("platform-student"))
            .andExpect(jsonPath("$.externalData.guest").value(false)).andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(get(BASE + "/me")).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.externalError.code").value("UNAUTHORIZED"));
        mvc.perform(patch(BASE + "/me/notifications/not-a-uuid/read")
            .header("Authorization", "Bearer " + token("platform-student", "")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.externalError.code").value("INVALID_REQUEST"));
    }
    @Test void productionHasNoGuestIssuerAndProtectedControllersRemainAvailable() throws Exception {
        assertTrue(context.getBeansOfType(DevJwtTokens.class).isEmpty());
        assertTrue(context.getBeansOfType(JwtEncoder.class).isEmpty());
        mvc.perform(post(BASE + "/dev/guest-sessions").header("Authorization", "Bearer " + token("platform-student", "")))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.externalError.code").value("NOT_FOUND"));
        mvc.perform(get(BASE + "/me/notifications").header("Authorization", "Bearer " + token("platform-student", "")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.externalData.items").isArray());
        String body = "{\"user_id\":\"platform-student\",\"notice_id\":\"notice-1\",\"content_version\":\"v1\",\"notify_candidate\":true}";
        mvc.perform(post(BASE + "/internal/recommendations/notifications").contentType("application/json").content(body)
            .header("Authorization", "Bearer " + token("integration", "")))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.externalError.code").value("FORBIDDEN"));
        mvc.perform(post(BASE + "/internal/recommendations/notifications").contentType("application/json").content(body)
            .header("Authorization", "Bearer " + token("integration", "notice:notify")))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.externalData.status").value("CREATED"));
    }
    @Test void externalSignatureDoesNotBypassAudienceIssuerOrExpiryValidation() throws Exception {
        for (String value : java.util.List.of(
                TestTokens.token(ENCODER, "student", "", "wrong-issuer", "haksapick", Instant.now().plusSeconds(60)),
                TestTokens.token(ENCODER, "student", "", ISSUER, "other-tool", Instant.now().plusSeconds(60)),
                TestTokens.token(ENCODER, "student", "", ISSUER, "haksapick", Instant.now().minusSeconds(5)))) {
            mvc.perform(get(BASE + "/me").header("Authorization", "Bearer " + value))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.externalError.code").value("UNAUTHORIZED"));
        }
    }
    static String token(String subject, String scope) {
        return TestTokens.token(ENCODER, subject, scope, ISSUER, "haksapick", Instant.now().plusSeconds(60));
    }
    /** Deliberately different test-only schema proves replacement, not a proposed platform schema. */
    @TestConfiguration static class PlatformAdapter {
        @Bean ApiResponseAdapter platformResponseAdapter() {
            return new ApiResponseAdapter() {
                public Object success(Object data) { return Map.of("externalData", data); }
                public Object error(String code, String message) { return Map.of("externalError", Map.of("code", code, "message", message)); }
            };
        }
    }
}
