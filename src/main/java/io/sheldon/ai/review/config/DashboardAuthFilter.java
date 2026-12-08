package io.sheldon.ai.review.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * 大盘与管理接口可选 HTTP Basic 鉴权过滤器
 * 当配置了 DASHBOARD_USERNAME 与 DASHBOARD_PASSWORD 时生效；留空则跳过鉴权
 *
 * @author Sheldon
 */
@Slf4j
@Component
public class DashboardAuthFilter extends OncePerRequestFilter {

    private static final String BASIC_PREFIX = "Basic ";

    @Value("${dashboard.auth.username:}")
    private String username;

    @Value("${dashboard.auth.password:}")
    private String password;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (!isAuthEnabled() || !requiresAuth(request.getRequestURI())) {
            filterChain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader("Authorization");
        if (isValidBasicAuth(authHeader)) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setHeader("WWW-Authenticate", "Basic realm=\"AI Review Dashboard\"");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"Unauthorized\"}");
    }

    private boolean isAuthEnabled() {
        return username != null && !username.isBlank()
                && password != null && !password.isBlank();
    }

    private boolean requiresAuth(String uri) {
        if (uri == null) {
            return false;
        }
        // Webhook 走独立签名校验，健康检查端点对外放行
        if (uri.startsWith("/review/webhook") || uri.startsWith("/actuator/health")) {
            return false;
        }
        return uri.equals("/")
                || uri.equals("/index.html")
                || uri.startsWith("/api/")
                || uri.startsWith("/review/daily_report");
    }

    private boolean isValidBasicAuth(String authHeader) {
        if (authHeader == null || !authHeader.startsWith(BASIC_PREFIX)) {
            return false;
        }
        try {
            String base64 = authHeader.substring(BASIC_PREFIX.length()).trim();
            String decoded = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
            int sep = decoded.indexOf(':');
            if (sep < 0) {
                return false;
            }
            String providedUser = decoded.substring(0, sep);
            String providedPass = decoded.substring(sep + 1);
            return constantTimeEquals(username, providedUser)
                    && constantTimeEquals(password, providedPass);
        } catch (IllegalArgumentException e) {
            log.debug("Invalid Basic Authorization header");
            return false;
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}
