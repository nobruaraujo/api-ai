package com.nobru.api_ai.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @Schema(example = "admin@barbearia.com.br")
        @NotBlank String email,

        @Schema(example = "minha-senha-forte", format = "password")
        @NotBlank String password
) {
}
