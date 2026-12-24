package com.nobru.api_ai.auth.controller;

import com.nobru.api_ai.auth.dto.AuthenticationResponse;
import com.nobru.api_ai.auth.dto.LoginRequest;
import com.nobru.api_ai.auth.dto.MeResponse;
import com.nobru.api_ai.auth.service.AuthenticationService;
import com.nobru.api_ai.auth.web.AuthPrincipal;
import com.nobru.api_ai.auth.web.OriginGuard;
import com.nobru.api_ai.auth.web.RefreshCookieFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.nobru.api_ai.api.utils.URLMapping.ROOT_API_AUTH;

@RestController
@RequestMapping(ROOT_API_AUTH)
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationService authenticationService;
    private final RefreshCookieFactory refreshCookieFactory;
    private final OriginGuard originGuard;

    @PostMapping("/login")
    public ResponseEntity<AuthenticationResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthenticationService.AuthenticationResult result = authenticationService.login(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookieFactory.create(result.refreshToken()).toString())
                .body(result.response());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthenticationResponse> refresh(HttpServletRequest request) {
        originGuard.verify(request);
        String rawToken = refreshCookieFactory.read(request).orElse(null);
        AuthenticationService.AuthenticationResult result = authenticationService.refresh(rawToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookieFactory.create(result.refreshToken()).toString())
                .body(result.response());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        originGuard.verify(request);
        refreshCookieFactory.read(request).ifPresent(authenticationService::logout);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookieFactory.expire().toString())
                .build();
    }

    @GetMapping("/me")
    public ResponseEntity<MeResponse> me(AuthPrincipal principal) {
        return ResponseEntity.ok(authenticationService.me(principal));
    }
}
