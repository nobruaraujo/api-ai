package com.nobru.api_ai.api.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;

public record BookingRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull
        Long barberId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "2027-01-15")
        @NotNull
        LocalDate date,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, type = "string", format = "time", example = "14:30:00")
        @NotNull
        LocalTime time,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull
        Long serviceTypeId
) {
}
