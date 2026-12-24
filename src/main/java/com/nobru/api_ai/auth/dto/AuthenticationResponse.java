package com.nobru.api_ai.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record AuthenticationResponse(
        @Schema(description = "JWT HS256. Enviar em `Authorization: Bearer <token>`",
                example = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig")
        String accessToken,

        @Schema(example = "Bearer")
        String tokenType,

        @Schema(description = "Validade do access token em segundos", example = "900")
        long expiresIn,

        UserSummary user,

        BusinessSummary business
) {
    public static AuthenticationResponse bearer(String accessToken, long expiresIn, UserSummary user, BusinessSummary business) {
        return new AuthenticationResponse(accessToken, "Bearer", expiresIn, user, business);
    }
}
