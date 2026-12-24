package com.nobru.api_ai.api.exception;

import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.web.servlet.error.DefaultErrorAttributes;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.WebRequest;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Shapes the errors rendered by the servlet container's /error page (unmapped route, unsupported
 * method, unexpected 500...) like {@link ApiErrorResponse}, so clients see a single error format.
 * Never exposes the exception message, class or stack trace.
 */
@Component
public class ApiErrorAttributes extends DefaultErrorAttributes {

    @Override
    public Map<String, Object> getErrorAttributes(WebRequest webRequest, ErrorAttributeOptions options) {
        Map<String, Object> defaults = super.getErrorAttributes(webRequest, ErrorAttributeOptions.defaults());
        HttpStatus status = resolve(defaults.get("status"));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.getReasonPhrase());
        body.put("message", messageFor(status));
        body.put("timestamp", LocalDateTime.now().withNano(0));
        return body;
    }

    private static HttpStatus resolve(Object status) {
        if (status instanceof Integer code) {
            HttpStatus resolved = HttpStatus.resolve(code);
            if (resolved != null) return resolved;
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private static String messageFor(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> "Requisição inválida";
            case NOT_FOUND -> "Recurso não encontrado";
            case METHOD_NOT_ALLOWED -> "Método não permitido para este recurso";
            case UNSUPPORTED_MEDIA_TYPE -> "Tipo de conteúdo não suportado";
            case NOT_ACCEPTABLE -> "Formato de resposta não suportado";
            default -> status.is5xxServerError() ? "Erro interno do servidor" : status.getReasonPhrase();
        };
    }
}
