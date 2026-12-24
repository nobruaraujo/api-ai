package com.nobru.api_ai.auth.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nobru.api_ai.api.exception.ApiErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * Renders 401/403 using the same {@link ApiErrorResponse} shape as the rest of the API.
 * No redirects, no WWW-Authenticate challenge that would trigger a browser login prompt.
 */
@Component
@RequiredArgsConstructor
public class SecurityErrorHandlers {

    private final ObjectMapper objectMapper;

    public AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, authException) ->
                write(response, HttpStatus.UNAUTHORIZED, "Autenticação obrigatória");
    }

    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) ->
                write(response, HttpStatus.FORBIDDEN, "Acesso negado");
    }

    private void write(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        if (response.isCommitted()) return;
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), ApiErrorResponse.builder()
                .status(status.getReasonPhrase())
                .message(message)
                .timestamp(LocalDateTime.now().withNano(0))
                .build());
    }
}
