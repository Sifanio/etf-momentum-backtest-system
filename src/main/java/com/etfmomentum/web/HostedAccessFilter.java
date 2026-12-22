package com.etfmomentum.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
import java.util.Base64;
import java.util.Set;

@Component
@Profile("hosted")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class HostedAccessFilter extends OncePerRequestFilter {
    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD");
    private final byte[] credentials;

    public HostedAccessFilter(@Value("${ETF_ACCESS_PASSWORD:}") String password) {
        if (password.isBlank() || password.length() < 16) {
            throw new IllegalStateException("Hosted mode requires an ETF_ACCESS_PASSWORD of at least 16 characters");
        }
        credentials = ("etf:" + password).getBytes(StandardCharsets.UTF_8);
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
        if (!authorized(request.getHeader(HttpHeaders.AUTHORIZATION))) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"ETF Momentum\", charset=\"UTF-8\"");
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        // Browser cross-origin forms cannot supply this header, and the app does not enable CORS.
        if (!READ_METHODS.contains(request.getMethod()) && !"1".equals(request.getHeader("X-ETF-Request"))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean authorized(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, "Basic ", 0, 6)) {
            return false;
        }
        try {
            byte[] supplied = Base64.getDecoder().decode(authorization.substring(6));
            return MessageDigest.isEqual(credentials, supplied);
        } catch (IllegalArgumentException invalidEncoding) {
            return false;
        }
    }
}
