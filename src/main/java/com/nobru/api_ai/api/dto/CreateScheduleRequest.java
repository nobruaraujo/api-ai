package com.nobru.api_ai.api.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record CreateScheduleRequest(
   @Schema(example = "2027-01-15")
   LocalDate date,

   @ArraySchema(arraySchema = @Schema(description = "Horários de início, um por atendimento"),
                schema = @Schema(type = "string", format = "time", example = "09:00:00"))
   List<LocalTime> slots
) {}
