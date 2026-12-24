package com.nobru.api_ai.api.controller;

import com.nobru.api_ai.api.domain.response.AvailableTimesResponse;
import com.nobru.api_ai.api.domain.schedule.Schedule;
import com.nobru.api_ai.api.dto.CreateScheduleRequest;
import com.nobru.api_ai.api.exception.ApiErrorResponse;
import com.nobru.api_ai.api.service.ScheduleService;
import com.nobru.api_ai.auth.web.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static com.nobru.api_ai.api.utils.URLMapping.ROOT_API_SCHEDULES;

@RestController
@RequestMapping(ROOT_API_SCHEDULES)
@Tag(name = "Agendas", description = "Horários de trabalho de cada barbeiro por dia")
@ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
@ApiResponse(responseCode = "404", description = "Barbeiro não existe ou pertence a outro negócio", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
public class ScheduleController {

    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping("/barbers/{barberId}")
    @Operation(summary = "Horários livres de um barbeiro num dia",
            description = "Lista vazia quando não há agenda cadastrada para o dia.")
    @ApiResponse(responseCode = "200", description = "OK")
    public AvailableTimesResponse getAvailableTimes(AuthPrincipal principal,
                                                    @Parameter(example = "1") @PathVariable Long barberId,
                                                    @Parameter(description = "Dia no formato ISO", example = "2027-01-15") @RequestParam LocalDate date) {
        List<LocalTime> times = scheduleService.getAvailableTimes(principal.businessId(), barberId, date);
        return new AvailableTimesResponse(date, times);
    }

    @PostMapping("/barbers/{barberId}")
    @Operation(summary = "Cria a agenda de um barbeiro num dia",
            description = "Cada item de `slots` vira um horário livre. A data não pode estar no passado e, se for hoje, "
                    + "os horários não podem já ter passado. Só pode existir uma agenda por barbeiro por dia.")
    @ApiResponse(responseCode = "200", description = "Agenda criada")
    @ApiResponse(responseCode = "400", description = "Data ou horários ausentes", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "O barbeiro já tem agenda neste dia", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Data ou horário no passado", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public Schedule createSchedule(AuthPrincipal principal,
                                   @Parameter(example = "1") @PathVariable Long barberId,
                                   @Valid @RequestBody CreateScheduleRequest request) {
        return scheduleService.createSchedule(principal.businessId(), barberId, request);
    }
}
