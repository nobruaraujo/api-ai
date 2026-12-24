package com.nobru.api_ai.api.domain.dto;


import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record ServiceTypeRequest(
        @JsonProperty("name")
        @Schema(example = "Corte + barba")
        @NotBlank
        String name,

        @JsonProperty("price")
        @Schema(example = "55.00")
        @NotNull
        @PositiveOrZero(message = "não pode ser negativo")
        BigDecimal price
) {
}
