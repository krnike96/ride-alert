package com.ridealert.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.common.config.AppProperties;
import com.ridealert.common.web.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private static AppProperties propsWithLimit(int limit) {
        return new AppProperties(
                new AppProperties.JwtProperties(
                        Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes()),
                        "ridealert-backend",
                        Duration.ofMinutes(15), Duration.ofHours(1),
                        Duration.ofDays(7), Duration.ofDays(30)
                ),
                new AppProperties.CorsProperties(List.of("http://localhost:5173")),
                new AppProperties.RetentionProperties(90),
                new AppProperties.CookieProperties(false, "Lax"),
                new AppProperties.RateLimitProperties(limit),
                true
        );
    }

    @Test
    void returns429ProblemDetailWhenAuthLimitExceeded() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), propsWithLimit(2));

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/admin/login");
            req.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/admin/login");
        blockedReq.setRemoteAddr("10.0.0.1");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isEqualTo("60");
        assertThat(blockedRes.getContentAsString()).contains("RATE_LIMITED");
    }

    @Test
    void normalizesUnknownAuthPathsIntoSingleBucket() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), propsWithLimit(2));

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/random-" + i);
            req.setRemoteAddr("10.0.0.2");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/random-999");
        blockedReq.setRemoteAddr("10.0.0.2");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());
        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    void skipsNonAuthPaths() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), propsWithLimit(1));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/actuator/health");
        assertThat(filter.shouldNotFilter(req)).isTrue();
        assertThat(CorrelationIdFilter.MDC_TRACE_ID).isEqualTo("traceId");
    }
}
