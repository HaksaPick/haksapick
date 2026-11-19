package com.haksapick.common;

import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Temporary local schema, not the platform CommonResponse. */
@Component
@Profile("dev")
public class DevApiResponseAdapter implements ApiResponseAdapter {
    public Object success(Object data) { return new Success(data); }
    public Object error(String code, String message) { return Map.of("payload", new Error(code, message)); }
    public record Success(Object data) {}
    public record Error(String code, String message) {}
}
