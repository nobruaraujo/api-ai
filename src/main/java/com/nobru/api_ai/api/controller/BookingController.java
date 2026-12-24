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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
    @ApiResponse(responseCode = "404", description = "Barbeiro, serviço ou horário não encontrado no negócio", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Horário já ocupado", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<BookingResponse> createBooking(AuthPrincipal principal, @RequestBody BookingRequest request) {
        BookingResponse booking = bookingService.createBooking(principal.businessId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(booking);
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
