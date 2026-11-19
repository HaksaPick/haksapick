package com.haksapick;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
@org.springframework.test.context.ActiveProfiles("dev")
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:build/test-jwt-boundary.db")
@AutoConfigureMockMvc
class JwtBoundaryTest {
 @Autowired MockMvc mvc;
 @Test void bootstrapsDevelopmentBearerWithoutCsrf() throws Exception {
 mvc.perform(post("/api/tools/haksapick/dev/guest-sessions"))
 .andExpect(status().isOk()).andExpect(jsonPath("$.data.accessToken").isString())
 .andExpect(jsonPath("$.data.userId").isString()).andExpect(jsonPath("$.data.guest").value(true))
 .andExpect(jsonPath("$.data.csrfToken").doesNotExist());
 }
 @Test void missingBearerGetsConsistentJsonError() throws Exception {
 mvc.perform(get("/api/tools/haksapick/me"))
 .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.payload.code").value("UNAUTHORIZED"));
 }
}