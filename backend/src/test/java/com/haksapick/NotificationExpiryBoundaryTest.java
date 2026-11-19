package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class NotificationExpiryBoundaryTest {
    @Test void expiredConnectionCannotReceiveChangesOrHeartbeatsBeforeServletTimeoutRuns() throws Exception {
        NotificationEvents events = new NotificationEvents();
        Instant expiry = Instant.now().plusSeconds(1);
        var mvc = MockMvcBuilders.standaloneSetup(new StreamController(events, expiry)).build();
        var result = mvc.perform(get("/events")).andReturn();
        try {
            while (Instant.now().isBefore(expiry)) Thread.sleep(10);
            events.notificationChanged(new NotificationEvents.Changed("owner"));
            events.heartbeat();
            String body = result.getResponse().getContentAsString();
            assertFalse(body.contains("notifications-changed"));
            assertFalse(body.contains("keepalive"));
        } finally {
            if (result.getRequest().isAsyncStarted()) result.getRequest().getAsyncContext().complete();
        }
    }
    @RestController
    static class StreamController {
        private final NotificationEvents events;
        private final Instant expiry;
        StreamController(NotificationEvents events, Instant expiry) { this.events = events; this.expiry = expiry; }
        @GetMapping(value="/events", produces=MediaType.TEXT_EVENT_STREAM_VALUE)
        SseEmitter stream() { return events.subscribe("owner", expiry); }
    }
}
