package com.etfmomentum.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;

@Component
@Profile("hosted")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class HostedRequestFilter extends OncePerRequestFilter {
    public static final String OWNER_SESSION = "etf.aiOwner";
    public static final String PUBLIC_AI = "etf.publicAi";
    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD");
    private static final long DAILY_WINDOW = Duration.ofDays(1).toNanos();
    private static final Duration OWNER_WINDOW = Duration.ofMinutes(10);
    private static final int OWNER_ATTEMPT_LIMIT = 6;
    private final byte[] ownerPassword;
    private final int dailyLimit;
    private final Deque<Long> visitorCalls = new ArrayDeque<>();
    private final Deque<Long> ownerAttempts = new ArrayDeque<>();

    public HostedRequestFilter(@Value("${ETF_ACCESS_PASSWORD:}") String password,
                               @Value("${app.ai.visitor-daily-limit:30}") int dailyLimit) {
        if (dailyLimit < 1) {
            throw new IllegalArgumentException("Visitor AI limit must be positive");
        }
        this.ownerPassword = password.length() >= 8 ? password.getBytes(StandardCharsets.UTF_8) : new byte[0];
        this.dailyLimit = dailyLimit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
        response.setHeader("X-Frame-Options", "DENY");
        if ("/healthz".equals(request.getRequestURI()) && READ_METHODS.contains(request.getMethod())) {
            response.setStatus(HttpServletResponse.SC_OK);
            return;
        }
        // Browser cross-origin forms cannot supply this header, and the app does not enable CORS.
        if (!READ_METHODS.contains(request.getMethod()) && !"1".equals(request.getHeader("X-ETF-Request"))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        String path = request.getRequestURI();
        if ("/api/ai/configured".equals(path)) {
            request.setAttribute(PUBLIC_AI, true);
        }
        if ("/api/ai/owner-session".equals(path) && "POST".equals(request.getMethod())) {
            unlockOwner(request, response);
            return;
        }
        chain.doFilter(request, response);
    }

    private void unlockOwner(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (ownerPassword.length == 0 || header == null || !header.startsWith("Bearer ")) {
            respond(response, HttpServletResponse.SC_UNAUTHORIZED, "{\"message\":\"站长密码不正确或尚未配置。\"}");
            return;
        }
        if (!allowAttempt(ownerAttempts, OWNER_ATTEMPT_LIMIT, OWNER_WINDOW.toNanos())) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(OWNER_WINDOW.toSeconds()));
            respond(response, 429, "{\"message\":\"站长解锁尝试次数过多，请稍后再试。\"}");
            return;
        }
        if (!MessageDigest.isEqual(ownerPassword, header.substring(7).getBytes(StandardCharsets.UTF_8))) {
            respond(response, HttpServletResponse.SC_UNAUTHORIZED, "{\"message\":\"站长密码不正确或尚未配置。\"}");
            return;
        }
        HttpSession session = request.getSession(true);
        request.changeSessionId();
        session.setAttribute(OWNER_SESSION, true);
        respond(response, HttpServletResponse.SC_OK, "{\"ownerUnlocked\":true}");
    }

    public boolean allowVisitorCall() {
        return allowAttempt(visitorCalls, dailyLimit, DAILY_WINDOW);
    }

    private boolean allowAttempt(Deque<Long> attempts, int limit, long window) {
        synchronized (attempts) {
            long now = System.nanoTime();
            while (!attempts.isEmpty() && now - attempts.peekFirst() >= window) {
                attempts.removeFirst();
            }
            if (attempts.size() >= limit) {
                return false;
            }
            attempts.addLast(now);
            return true;
        }
    }

    private void respond(HttpServletResponse response, int status, String body) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(body);
    }
}
