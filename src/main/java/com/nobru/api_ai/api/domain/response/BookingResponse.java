package com.nobru.api_ai.api.domain.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record BookingResponse(
   @Schema(example = "10")
   Long id,

   @Schema(example = "1")
   Long barberId,

   @Schema(description = "Ainda não preenchido (sempre null)", nullable = true)
   String customerName,

   ServiceTypeResponse serviceType,

   @Schema(description = "Data e hora ISO-8601 sem fuso", example = "2027-01-15T14:30:00")
   String scheduledDateTime,

   @Schema(example = "SCHEDULED")
   String status
) {}
