package com.nobru.api_ai.api.controller;

import com.nobru.api_ai.api.domain.Barber;
import com.nobru.api_ai.api.domain.dto.CreateBarberRequest;
import com.nobru.api_ai.api.exception.ApiErrorResponse;
import com.nobru.api_ai.api.service.BarberService;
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

import java.util.List;

import static com.nobru.api_ai.api.utils.URLMapping.ROOT_API_BARBERS;

@RestController
@RequestMapping(ROOT_API_BARBERS)
@Tag(name = "Barbeiros")
@ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
public class BarberController {

    private final BarberService barberService;

    public BarberController(BarberService barberService) {
        this.barberService = barberService;
    }

    @PostMapping
    @Operation(summary = "Cadastra um barbeiro",
            description = "O nome é gravado em maiúsculas e é único dentro do negócio do token.")
    @ApiResponse(responseCode = "201", description = "Criado")
    @ApiResponse(responseCode = "400", description = "Nome ausente", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Já existe um barbeiro com esse nome no negócio", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<Barber> createBarber(AuthPrincipal principal, @Valid @RequestBody CreateBarberRequest request) {
        Barber barber = barberService.createBarber(principal.businessId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(barber);
    }

    @GetMapping
    @Operation(summary = "Lista os barbeiros do negócio", description = "Ordenados por nome.")
    @ApiResponse(responseCode = "200", description = "OK (lista vazia se não houver barbeiros)")
    public List<Barber> listBarbers(AuthPrincipal principal) {
        return barberService.getAllBarbers(principal.businessId());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Busca um barbeiro pelo id")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Não existe ou pertence a outro negócio", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<Barber> getBarber(AuthPrincipal principal, @Parameter(example = "1") @PathVariable Long id) {
        return ResponseEntity.ok(barberService.getBarberById(principal.businessId(), id));
    }
}
