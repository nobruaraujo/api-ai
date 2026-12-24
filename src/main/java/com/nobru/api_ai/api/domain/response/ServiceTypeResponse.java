package com.nobru.api_ai.api.domain.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

public record ServiceTypeResponse(
    @Schema(example = "1") Long id,
    @Schema(example = "Corte + barba") String name,
    @Schema(example = "55.00") BigDecimal price
) {}
