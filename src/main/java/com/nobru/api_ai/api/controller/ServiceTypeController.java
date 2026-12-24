package com.nobru.api_ai.api.controller;

import com.nobru.api_ai.api.domain.ServiceType;
import com.nobru.api_ai.api.domain.dto.ServiceTypeRequest;
import com.nobru.api_ai.api.exception.ApiErrorResponse;
import com.nobru.api_ai.api.service.ServiceTypeService;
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

import static com.nobru.api_ai.api.utils.URLMapping.ROOT_API_SERVICE_TYPE;

@RestController
@RequestMapping(ROOT_API_SERVICE_TYPE)
@Tag(name = "Serviços", description = "Serviços oferecidos pela barbearia (corte, barba...) e seus preços")
@ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
public class ServiceTypeController {

    private final ServiceTypeService service;

    public ServiceTypeController(ServiceTypeService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Cadastra um serviço")
    @ApiResponse(responseCode = "201", description = "Criado")
    @ApiResponse(responseCode = "400", description = "Campos ausentes ou inválidos", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<ServiceType> createService(AuthPrincipal principal, @Valid @RequestBody ServiceTypeRequest request) {
        ServiceType barbershopService = service.createService(principal.businessId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(barbershopService);
    }

    @GetMapping
    @Operation(summary = "Lista os serviços do negócio", description = "Ordenados por nome.")
    @ApiResponse(responseCode = "200", description = "OK (lista vazia se não houver serviços)")
    public List<ServiceType> listServices(AuthPrincipal principal) {
        return service.getAllServices(principal.businessId());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Busca um serviço pelo id")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Não existe ou pertence a outro negócio", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    public ResponseEntity<ServiceType> getService(AuthPrincipal principal, @Parameter(example = "1") @PathVariable Long id) {
        ServiceType barbershopService = service.getServiceById(principal.businessId(), id);
        return ResponseEntity.ok(barbershopService);
    }
}
