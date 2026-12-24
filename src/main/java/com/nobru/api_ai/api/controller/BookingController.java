package com.nobru.api_ai.api.controller;

import com.nobru.api_ai.api.domain.dto.BookingRequest;
import com.nobru.api_ai.api.domain.response.BookingResponse;
import com.nobru.api_ai.api.exception.ApiErrorResponse;
import com.nobru.api_ai.api.service.BookingService;
import com.nobru.api_ai.auth.web.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

import static com.nobru.api_ai.api.utils.URLMapping.ROOT_API_BOOKINGS;

@RestController
@RequestMapping(ROOT_API_BOOKINGS)
@Tag(name = "Agendamentos")
@ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    @Operation(summary = "Agenda um horário",
            description = "Reserva o horário na agenda do barbeiro naquele dia. A agenda precisa ter sido criada antes "
                    + "em `POST /api/schedules/barbers/{barberId}` e o horário precisa estar livre.")
    @ApiResponse(responseCode = "201", description = "Agendado")
    @ApiResponse(responseCode = "400", description = "Campos ausentes ou inválidos", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "Barbeiro, serviço, agenda do dia ou horário não encontrado no negócio", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Horário já ocupado", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<BookingResponse> createBooking(AuthPrincipal principal, @Valid @RequestBody BookingRequest request) {
        BookingResponse booking = bookingService.createBooking(principal.businessId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(booking);
    }

    @GetMapping
    @Operation(summary = "Lista os agendamentos do negócio",
            description = "Ordenados por data e hora. Filtros opcionais e combináveis: barbeiro e dia.")
    @ApiResponse(responseCode = "200", description = "OK (lista vazia se nada for encontrado)")
    @ApiResponse(responseCode = "400", description = "Filtro em formato inválido", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public List<BookingResponse> listBookings(AuthPrincipal principal,
                                              @Parameter(description = "Só os agendamentos deste barbeiro", example = "1")
                                              @RequestParam(required = false) Long barberId,
                                              @Parameter(description = "Só os agendamentos deste dia (ISO)", example = "2027-01-15")
                                              @RequestParam(required = false) LocalDate date) {
        return bookingService.listBookings(principal.businessId(), barberId, date);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Busca um agendamento pelo id")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Não existe ou pertence a outro negócio", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<BookingResponse> findBooking(AuthPrincipal principal, @Parameter(example = "1") @PathVariable Long id) {
        BookingResponse booking = bookingService.getBookById(principal.businessId(), id);
        return ResponseEntity.ok(booking);
    }
}
