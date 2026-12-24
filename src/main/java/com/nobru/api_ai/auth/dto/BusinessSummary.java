package com.nobru.api_ai.auth.dto;

import com.nobru.api_ai.auth.domain.Role;
import io.swagger.v3.oas.annotations.media.Schema;

public record BusinessSummary(
        @Schema(example = "1") Long id,
        @Schema(example = "Irmandade Barbearia") String name,
        @Schema(description = "Papel do usuário neste negócio", example = "OWNER") Role role
) {
}
