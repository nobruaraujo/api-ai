package com.nobru.api_ai.api.domain.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record CreateBarberRequest(
        @JsonProperty("name")
        @Schema(description = "Gravado em maiúsculas; único por negócio", example = "João")
        @NotBlank()
        String name
) {}
