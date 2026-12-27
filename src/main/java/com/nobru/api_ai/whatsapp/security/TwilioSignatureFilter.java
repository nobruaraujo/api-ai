package com.nobru.api_ai.whatsapp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nobru.api_ai.api.exception.ApiErrorResponse;
import com.twilio.security.RequestValidator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Rejects any request to the Twilio webhook that is not provably signed by Twilio.
 *
 * <p>Checks, in order: the X-Twilio-Signature header over the exact public URL
 * ({@code twilio.webhook.url}), the AccountSid and the destination number (To).
 * Nothing from the request body is logged on failure — at most the MessageSid, when it has the SID format.
 */
@Component
@Slf4j
public class TwilioSignatureFilter extends OncePerRequestFilter {

    public static final String WEBHOOK_PATH = "/whatsapp/callback";
    private static final String SIGNATURE_HEADER = "X-Twilio-Signature";
    private static final Pattern MESSAGE_SID = Pattern.compile("(SM|MM)[0-9a-fA-F]{32}");

    private final TwilioWebhookProperties properties;
    private final ObjectMapper objectMapper;
    private final RequestValidator requestValidator;

    public TwilioSignatureFilter(TwilioWebhookProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.requestValidator = new RequestValidator(
                properties.getAuth().getToken() == null ? "" : properties.getAuth().getToken());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !(HttpMethod.POST.matches(request.getMethod()) && WEBHOOK_PATH.equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String signature = request.getHeader(SIGNATURE_HEADER);
        Map<String, String> params = flatten(request.getParameterMap());
        String messageSid = params.getOrDefault("MessageSid", "unknown");

        if (signature == null || signature.isBlank()) {
            reject(response, messageSid, "missing signature header");
            return;
        }
        if (!requestValidator.validate(properties.getWebhook().getUrl(), params, signature)) {
            reject(response, messageSid, "invalid signature");
            return;
        }
        if (!matches(properties.getAccount().getSid(), params.get("AccountSid"))) {
            reject(response, messageSid, "unexpected AccountSid");
            return;
        }
        if (!matches(properties.getWhatsapp().getNumber(), params.get("To"))) {
            reject(response, messageSid, "unexpected destination number");
            return;
        }

        chain.doFilter(request, response);
    }

    private static boolean matches(String expected, String actual) {
        return expected != null && !expected.isBlank() && expected.equals(actual);
    }

    private static Map<String, String> flatten(Map<String, String[]> parameterMap) {
        Map<String, String> params = new HashMap<>();
        parameterMap.forEach((key, values) -> {
            if (values != null && values.length > 0) params.put(key, values[0]);
        });
        return params;
    }

    private void reject(HttpServletResponse response, String messageSid, String reason) throws IOException {
        log.warn("Rejected Twilio webhook call ({}). MessageSid={}", reason,
                MESSAGE_SID.matcher(messageSid).matches() ? messageSid : "unknown");
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), ApiErrorResponse.builder()
                .status(HttpStatus.FORBIDDEN.getReasonPhrase())
                .message("Assinatura Twilio inválida")
                .timestamp(LocalDateTime.now().withNano(0))
                .build());
    }
}
