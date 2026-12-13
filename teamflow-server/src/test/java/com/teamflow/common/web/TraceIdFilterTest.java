package com.teamflow.common.web;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** TraceId 生成与透传规则，见 docs/TECHNICAL_DESIGN.md 13.1。 */
class TraceIdFilterTest {

    @Test
    void generatesTraceIdWhenHeaderMissing() throws Exception {
        TraceIdFilter filter = new TraceIdFilter(false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users/me");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> duringChain = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> duringChain.set(MDC.get(TraceIds.MDC_KEY)));

        String header = response.getHeader(TraceIds.HEADER);
        assertNotNull(header);
        assertEquals(header, duringChain.get());
        assertNull(MDC.get(TraceIds.MDC_KEY), "过滤器结束后必须清理 MDC");
    }

    @Test
    void ignoresInboundHeaderWhenNotTrusted() throws Exception {
        TraceIdFilter filter = new TraceIdFilter(false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users/me");
        request.addHeader(TraceIds.HEADER, "client-supplied-1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertNotEquals("client-supplied-1", response.getHeader(TraceIds.HEADER));
    }

    @Test
    void keepsWellFormedInboundHeaderWhenTrusted() throws Exception {
        TraceIdFilter filter = new TraceIdFilter(true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users/me");
        request.addHeader(TraceIds.HEADER, "proxy-abc-123");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertEquals("proxy-abc-123", response.getHeader(TraceIds.HEADER));
    }

    @Test
    void rejectsMalformedInboundHeaderEvenWhenTrusted() throws Exception {
        TraceIdFilter filter = new TraceIdFilter(true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users/me");
        request.addHeader(TraceIds.HEADER, "bad value with spaces");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertNotEquals("bad value with spaces", response.getHeader(TraceIds.HEADER));
    }
}
