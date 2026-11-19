package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.*;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.*;

@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:build/test-guest-identity.db")
@AutoConfigureMockMvc
class GuestIdentityTest {
    static final String BASE = "/api/tools/haksapick";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired NotificationRepository notifications;
    @Autowired NotificationService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;
    @Autowired JwtDecoder decoder;
    private final List<MvcResult> streams = new ArrayList<>();
    @BeforeEach void clear() { notifications.deleteAll(); }
    @AfterEach void close() {
        for (var stream : streams) if (stream.getRequest().isAsyncStarted()) stream.getRequest().getAsyncContext().complete();
    }
    @Test void bootstrapsHttpOnlyCredentialAndRenewsSameIdentityWithoutExposingCredentialOrCsrf() throws Exception {
        var first = mvc.perform(post(BASE + "/dev/guest-sessions").secure(true).param("userId", "injected"))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")).andReturn();
        Cookie cookie = first.getResponse().getCookie("haksapick_guest");
        assertNotNull(cookie); assertTrue(cookie.isHttpOnly()); assertTrue(cookie.getSecure());
        assertEquals("Lax", cookie.getAttribute("SameSite")); assertEquals("/api", cookie.getPath());
        assertEquals(30 * 24 * 60 * 60, cookie.getMaxAge());
        var data = json.readTree(first.getResponse().getContentAsByteArray()).get("data");
        assertNotEquals("injected", data.get("userId").asText());
        assertFalse(data.has("csrfToken")); assertFalse(first.getResponse().getContentAsString().contains(cookie.getValue()));
        Jwt jwt = decoder.decode(data.get("accessToken").asText());
        assertEquals(Instant.parse(data.get("expiresAt").asText()), jwt.getExpiresAt());
        assertEquals(data.get("userId").asText(), jwt.getSubject()); assertNull(jwt.getClaim("scope"));
        assertTrue(jwt.getExpiresAt().isAfter(Instant.now()));
        assertTrue(jwt.getExpiresAt().isBefore(Instant.now().plusSeconds(601)));
        mvc.perform(post(BASE + "/dev/guest-sessions").cookie(cookie))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value(jwt.getSubject()))
            .andExpect(header().doesNotExist("Set-Cookie"));
        String stored = jdbc.queryForObject("SELECT token_hash FROM guest_sessions WHERE user_id = ?", String.class, jwt.getSubject());
        assertNotEquals(cookie.getValue(), stored); assertEquals(64, stored.length());
    }
    @Test void cookieAloneCannotAuthenticateAnyUserEndpoint() throws Exception {
        Guest guest = guest();
        for (String path : List.of("/me", "/me/notices", "/me/notifications", "/me/notifications/unread-count", "/me/notifications/events")) {
            mvc.perform(get(BASE + path).cookie(guest.cookie())).andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.payload.code").value("UNAUTHORIZED"));
        }
        mvc.perform(patch(BASE + "/me/notifications/by-notice/read").param("noticeId", "notice-1").cookie(guest.cookie()))
            .andExpect(status().isUnauthorized());
    }
    @Test void rejectsExpiredForgedWrongIssuerAudienceAndMissingSubjectTokens() throws Exception {
        Guest guest = guest();
        String forged = guest.token().substring(0, guest.token().lastIndexOf('.') + 1) + "A".repeat(342);
        for (String token : List.of(forged, "invalid", TestTokens.token(encoder, guest.id(), "", "urn:haksapick:local-dev", "haksapick", Instant.now().minusSeconds(10)),
                TestTokens.token(encoder, guest.id(), "", "wrong-issuer", "haksapick", Instant.now().plusSeconds(60)),
                TestTokens.token(encoder, guest.id(), "", "urn:haksapick:local-dev", "other-tool", Instant.now().plusSeconds(60)),
                TestTokens.token(encoder, " ", ""))) {
            mvc.perform(get(BASE + "/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.payload.code").value("UNAUTHORIZED"));
        }
    }
    @Test void rejectsTokensWithoutExpiryOrSubject() throws Exception {
        var withoutExpiry = JwtClaimsSet.builder().issuer("urn:haksapick:local-dev").subject("student")
            .audience(List.of("haksapick")).issuedAt(Instant.now()).build();
        var withoutSubject = JwtClaimsSet.builder().issuer("urn:haksapick:local-dev")
            .audience(List.of("haksapick")).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        for (var claims : List.of(withoutExpiry, withoutSubject)) {
            String token = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
            for (String path : List.of("/me", "/me/notifications/events")) {
                mvc.perform(get(BASE + path).header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized()).andExpect(content().contentTypeCompatibleWith("application/json"))
                    .andExpect(jsonPath("$.payload.code").value("UNAUTHORIZED"));
            }
        }
    }
    @Test void missingAudienceReturnsAdapterUnauthorizedInsteadOfServerFailure() throws Exception {
        var claims = JwtClaimsSet.builder().issuer("urn:haksapick:local-dev").subject("student")
            .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        String token = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        mvc.perform(get(BASE + "/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.payload.code").value("UNAUTHORIZED"));
    }
    @Test void separatesListsReadOwnershipAndPreservesFirstReadWithoutCsrf() throws Exception {
        Guest first = guest(), second = guest();
        var mine = create(first, "v1"); var theirs = create(second, "v1");
        mvc.perform(get(BASE + "/me/notifications").header("Authorization", "Bearer " + first.token()).param("userId", second.id()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(1))
            .andExpect(jsonPath("$.data.items[0].id").value(mine.notificationId().toString()));
        mvc.perform(patch(BASE + "/me/notifications/" + theirs.notificationId() + "/read").header("Authorization", "Bearer " + first.token()))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.payload.code").value("NOT_FOUND"));
        String path = BASE + "/me/notifications/" + mine.notificationId() + "/read";
        var read = mvc.perform(patch(path).header("Authorization", "Bearer " + first.token())).andExpect(status().isOk()).andReturn();
        String readAt = json.readTree(read.getResponse().getContentAsByteArray()).get("data").get("readAt").asText();
        mvc.perform(patch(path).header("Authorization", "Bearer " + first.token())).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.readAt").value(readAt));
        assertNull(notifications.findById(theirs.notificationId()).orElseThrow().getReadAt());
    }
    @Test void ordinaryGuestCannotCallInternalEndpointAndOnlyScopedJwtCan() throws Exception {
        Guest guest = guest(); String path = BASE + "/internal/recommendations/notifications";
        String body = json.writeValueAsString(new RecommendationNotificationRequest(guest.id(), "notice-1", "v1", true));
        mvc.perform(post(path).contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post(path).contentType("application/json").content(body).header("Authorization", "Bearer " + guest.token()))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.payload.code").value("FORBIDDEN"));
        mvc.perform(post(path).contentType("application/json").content(body).header("X-Internal-Api-Key", "obsolete"))
            .andExpect(status().isUnauthorized());
        mvc.perform(post(path).contentType("application/json").content(body)
            .header("Authorization", "Bearer " + TestTokens.token(encoder, "integration", "notice:notify")))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("CREATED"));
    }
    @Test void invalidInputAndUnknownRoutesHaveConsistentErrorEnvelope() throws Exception {
        Guest guest = guest();
        mvc.perform(patch(BASE + "/me/notifications/not-a-uuid/read").header("Authorization", "Bearer " + guest.token()))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.payload.code").value("INVALID_REQUEST"));
        mvc.perform(get(BASE + "/missing").header("Authorization", "Bearer " + guest.token()))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.payload.code").value("NOT_FOUND"));
    }
    @Test void renewalExpiryIsCappedByPersistentCredentialAndExpiredCredentialCreatesNewGuestWithoutDeletingHistory() throws Exception {
        Guest first = guest(); var created = create(first, "v1");
        Instant cap = Instant.now().plusSeconds(45);
        jdbc.update("UPDATE guest_sessions SET expires_at = ? WHERE user_id = ?", cap.toEpochMilli(), first.id());
        var renewal = mvc.perform(post(BASE + "/dev/guest-sessions").cookie(first.cookie())).andExpect(status().isOk()).andReturn();
        var data = json.readTree(renewal.getResponse().getContentAsByteArray()).get("data");
        assertEquals(first.id(), data.get("userId").asText());
        assertFalse(decoder.decode(data.get("accessToken").asText()).getExpiresAt().isAfter(cap));
        jdbc.update("UPDATE guest_sessions SET expires_at = ? WHERE user_id = ?", 1L, first.id());
        mvc.perform(post(BASE + "/dev/guest-sessions").cookie(first.cookie())).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.userId").value(org.hamcrest.Matchers.not(first.id())));
        assertTrue(notifications.findById(created.notificationId()).isPresent());
    }
    @Test void streamStaysEventStreamAndTimeoutNeverExceedsBearerExpiry() throws Exception {
        Guest guest = guest();
        String token = TestTokens.token(encoder, guest.id(), "", "urn:haksapick:local-dev", "haksapick", Instant.now().plusSeconds(20));
        var stream = mvc.perform(get(BASE + "/me/notifications/events").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(request().asyncStarted())
            .andExpect(content().contentTypeCompatibleWith("text/event-stream")).andReturn();
        streams.add(stream);
        assertTrue(stream.getRequest().getAsyncContext().getTimeout() > 0);
        assertTrue(stream.getRequest().getAsyncContext().getTimeout() <= 20_000);
        Guest second = guest(); create(second, "v1");
        assertFalse(stream.getResponse().getContentAsString().contains("event:notifications-changed"));
        create(guest, "v1"); assertTrue(stream.getResponse().getContentAsString().contains("event:notifications-changed"));
        assertFalse(stream.getResponse().getContentAsString().contains("{\"data\""));
    }
    private Guest guest() throws Exception {
        var result = mvc.perform(post(BASE + "/dev/guest-sessions")).andExpect(status().isOk()).andReturn();
        var body = json.readTree(result.getResponse().getContentAsByteArray()).get("data");
        return new Guest(result.getResponse().getCookie("haksapick_guest"), body.get("userId").asText(), body.get("accessToken").asText());
    }
    private NotificationService.CreationResult create(Guest guest, String version) {
        return service.createFromRecommendation(new RecommendationNotificationRequest(guest.id(), "notice-1", version, true, "?? ??? ?? ??"));
    }
    private record Guest(Cookie cookie, String id, String token) {}
}
