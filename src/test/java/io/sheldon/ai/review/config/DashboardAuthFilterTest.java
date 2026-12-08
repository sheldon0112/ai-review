package io.sheldon.ai.review.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DashboardAuthFilterTest {

    private DashboardAuthFilter filter;
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        filter = new DashboardAuthFilter();
        filterChain = mock(FilterChain.class);
        ReflectionTestUtils.setField(filter, "username", "admin");
        ReflectionTestUtils.setField(filter, "password", "secret123");
    }

    @Test
    void shouldRejectUnauthenticatedDashboardApiRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/review/logs");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        verify(filterChain, never()).doFilter(request, response);
    }

    @Test
    void shouldAllowValidBasicAuthCredentials() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/review/logs");
        String token = Base64.getEncoder().encodeToString("admin:secret123".getBytes(StandardCharsets.UTF_8));
        request.addHeader("Authorization", "Basic " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertEquals(200, response.getStatus());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldBypassAuthForWebhookAndHealthEndpoint() throws Exception {
        MockHttpServletRequest webhookReq = new MockHttpServletRequest("POST", "/review/webhook");
        MockHttpServletResponse webhookRes = new MockHttpServletResponse();
        filter.doFilter(webhookReq, webhookRes, filterChain);
        verify(filterChain).doFilter(webhookReq, webhookRes);

        MockHttpServletRequest healthReq = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse healthRes = new MockHttpServletResponse();
        filter.doFilter(healthReq, healthRes, filterChain);
        verify(filterChain).doFilter(healthReq, healthRes);
    }

    @Test
    void shouldBypassAuthWhenCredentialsNotConfigured() throws Exception {
        ReflectionTestUtils.setField(filter, "username", "");
        ReflectionTestUtils.setField(filter, "password", "");

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/review/logs");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertEquals(200, response.getStatus());
        verify(filterChain).doFilter(request, response);
    }
}
