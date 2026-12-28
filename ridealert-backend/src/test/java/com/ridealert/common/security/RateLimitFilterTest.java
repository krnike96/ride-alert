package com.ridealert.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridealert.common.web.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    @Test
    void returns429ProblemDetailWhenAuthLimitExceeded() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), 2);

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
    void skipsNonAuthPaths() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), 1);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/actuator/health");
        assertThat(filter.shouldNotFilter(req)).isTrue();

        // Also ensure CorrelationIdFilter constant stays referenced cleanly
        assertThat(CorrelationIdFilter.MDC_TRACE_ID).isEqualTo("traceId");
    }
}
