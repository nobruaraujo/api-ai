package com.nobru.api_ai.auth.web;

import com.nobru.api_ai.api.exception.DomainException;
import com.nobru.api_ai.auth.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * CSRF mitigation for the cookie-backed endpoints (refresh/logout).
 *
 * <p>Those endpoints authenticate with a cross-site cookie, so a malicious page could try to
 * trigger them from the browser. We therefore reject any request whose {@code Origin} (or
 * {@code Referer}) header is present but not in {@code auth.cors.allowed-origins}.
 * Requests without an Origin header (server-to-server, curl) are allowed, since browsers
 * always send Origin on cross-site POSTs.
 */
@Component
@RequiredArgsConstructor
public class OriginGuard {

    private final AuthProperties authProperties;

    public void verify(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin == null || origin.isBlank()) {
            origin = originFromReferer(request.getHeader(HttpHeaders.REFERER));
        }
        if (origin == null || origin.isBlank()) {
            return;
        }
        if (!authProperties.getCors().getAllowedOrigins().contains(origin)) {
            throw new ForbiddenOriginException();
        }
    }

    private static String originFromReferer(String referer) {
        if (referer == null || referer.isBlank()) return null;
        try {
            java.net.URI uri = java.net.URI.create(referer);
            if (uri.getScheme() == null || uri.getHost() == null) return null;
            String origin = uri.getScheme() + "://" + uri.getHost();
            return uri.getPort() == -1 ? origin : origin + ":" + uri.getPort();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static class ForbiddenOriginException extends DomainException {
        public ForbiddenOriginException() {
            super("Origem não permitida", HttpStatus.FORBIDDEN);
        }
    }
}
