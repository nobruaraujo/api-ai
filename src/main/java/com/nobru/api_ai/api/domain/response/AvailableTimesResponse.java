package com.nobru.api_ai.api.domain.response;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record AvailableTimesResponse(
        @Schema(example = "2027-01-15")
        LocalDate date,

        @ArraySchema(schema = @Schema(type = "string", format = "time", example = "09:00:00"))
        List<LocalTime> availableTimes
) {}
