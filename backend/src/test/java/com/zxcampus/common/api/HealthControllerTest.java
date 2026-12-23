package com.zxcampus.common.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import tools.jackson.databind.ObjectMapper;
import com.zxcampus.common.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HealthController.class)
@Import(SecurityConfig.class)
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void healthIsPublicAndReturnsTraceHeader() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(result -> assertThat(result.getResponse().getHeader(TraceIdFilter.HEADER)).isNotBlank());
    }

    @Test
    void anonymousRequestGets401JsonError() throws Exception {
        mockMvc.perform(get("/api/v1/protected-check"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void stateChangingRequestRequiresCsrfToken() throws Exception {
        mockMvc.perform(post("/api/v1/health"))
                .andExpect(status().isForbidden());
    }

    @Test
    void csrfEndpointIssuesCookieAndPostWithTokenPassesCsrfCheck() throws Exception {
        var result = mockMvc.perform(get("/api/v1/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andReturn();
        jakarta.servlet.http.Cookie csrfCookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(csrfCookie).isNotNull();

        mockMvc.perform(post("/api/v1/health")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue()))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void passwordEncoderUsesBcrypt() {
        String encoded = passwordEncoder.encode("sample-password");
        assertThat(encoded).startsWith("$2");
        assertThat(passwordEncoder.matches("sample-password", encoded)).isTrue();
    }

    @Test
    void apiErrorContainsCodeMessageAndTraceId() throws Exception {
        ApiError error = new ApiError("VALIDATION_ERROR", "请求参数不合法", "01234567-89ab-cdef");
        assertThat(objectMapper.writeValueAsString(error)).contains("VALIDATION_ERROR", "01234567-89ab-cdef");
    }
}
