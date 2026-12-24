package com.nobru.api_ai.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record UserSummary(
        @Schema(example = "1") Long id,
        @Schema(example = "Irmandade Barbearia Owner") String name,
        @Schema(example = "admin@barbearia.com.br") String email
) {
}
