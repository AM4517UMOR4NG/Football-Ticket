package com.example.ticketbooking.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestCorrelationFilterTest {

    private final RequestCorrelationFilter filter = new RequestCorrelationFilter();

    @Test
    void echoesValidIncomingRequestIdAndCleansMdcAfterChain() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/events");
        request.addHeader(RequestCorrelationFilter.REQUEST_ID_HEADER, "req-2026_abc.01");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> observedMdc = new AtomicReference<>();

        FilterChain chain = (req, res) -> observedMdc.set(MDC.get(RequestCorrelationFilter.MDC_KEY));
        filter.doFilterInternal(request, response, chain);

        assertThat(observedMdc.get()).isEqualTo("req-2026_abc.01");
        assertThat(response.getHeader(RequestCorrelationFilter.REQUEST_ID_HEADER)).isEqualTo("req-2026_abc.01");
        assertThat(request.getAttribute(RequestCorrelationFilter.MDC_KEY)).isEqualTo("req-2026_abc.01");
        assertThat(MDC.get(RequestCorrelationFilter.MDC_KEY)).isNull();
    }

    @Test
    void generatesSafeIdWhenHeaderMissingOrMalformed() throws Exception {
        MockHttpServletRequest missingReq = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse missingRes = new MockHttpServletResponse();
        filter.doFilterInternal(missingReq, missingRes, (req, res) -> {});
        assertThat(missingRes.getHeader(RequestCorrelationFilter.REQUEST_ID_HEADER))
                .isNotNull()
                .matches("^[a-f0-9]{16}$");

        MockHttpServletRequest maliciousReq = new MockHttpServletRequest("GET", "/api/events");
        maliciousReq.addHeader(RequestCorrelationFilter.REQUEST_ID_HEADER, "bad id; log=forged");
        MockHttpServletResponse maliciousRes = new MockHttpServletResponse();
        filter.doFilterInternal(maliciousReq, maliciousRes, (req, res) -> {});
        assertThat(maliciousRes.getHeader(RequestCorrelationFilter.REQUEST_ID_HEADER))
                .isNotEqualTo("bad id; log=forged")
                .matches("^[a-f0-9]{16}$");
        assertThat(MDC.get(RequestCorrelationFilter.MDC_KEY)).isNull();
    }
}
