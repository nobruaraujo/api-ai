package com.nobru.api_ai.auth.web;

import com.nobru.api_ai.auth.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class RefreshCookieFactory {

    public static final String COOKIE_NAME = "refresh_token";
    public static final String COOKIE_PATH = "/api/auth";

    private final AuthProperties authProperties;

    public ResponseCookie create(String rawToken) {
        return build(rawToken, authProperties.getRefreshTokenTtl());
    }

    public ResponseCookie expire() {
        return build("", Duration.ZERO);
    }

    public Optional<String> read(HttpServletRequest request) {
        if (request.getCookies() == null) return Optional.empty();
        return Arrays.stream(request.getCookies())
                .filter(cookie -> COOKIE_NAME.equals(cookie.getName()))
                .map(jakarta.servlet.http.Cookie::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst();
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(authProperties.getRefreshCookie().isSecure())
                .sameSite(authProperties.getRefreshCookie().getSameSite())
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
