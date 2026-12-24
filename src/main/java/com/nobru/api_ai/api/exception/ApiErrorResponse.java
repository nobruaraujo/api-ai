package com.nobru.api_ai.api.exception;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.LocalDateTime;

@Builder
@Schema(description = "Formato padrão de erro de toda a API")
public record ApiErrorResponse(
        @Schema(description = "Reason phrase do HTTP status", example = "Not Found")
        String status,
        @Schema(example = "Barbeiro não encontrado")
        String message,
        @Schema(example = "2027-01-15T14:30:00")
        LocalDateTime timestamp
) {
}
