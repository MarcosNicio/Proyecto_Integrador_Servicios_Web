package com.veterinaria.expediente.controller;

import com.veterinaria.expediente.dto.ConsultaSoapRequestDTO;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO;
import com.veterinaria.expediente.service.ConsultaSoapService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consulta médica SOAP. La guarda el veterinario de la cita (o el administrador) al terminar la atención.
 */
@RestController
@RequestMapping("/api/consultas-soap")
@RequiredArgsConstructor
@Tag(name = "Expediente clínico", description = "Consultas SOAP, recetas, carnet de vacunación e historial")
public class ConsultaSoapController {

    private final ConsultaSoapService consultaService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'VETERINARIO')")
    @Operation(summary = "Guardar la consulta SOAP de una cita",
            description = "Guarda la consulta y, en la misma transacción: actualiza el peso de la mascota, emite la "
                    + "receta, registra las vacunas en el carnet, descuenta del inventario los insumos aplicados, "
                    + "pasa la cita a COMPLETADA y crea la orden de cobro en PENDIENTE_COBRO (servicio base más "
                    + "insumos). Si algo falla, no se guarda nada.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Consulta guardada y orden de cobro creada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos, insumo inactivo o de tienda, o próxima dosis no futura"),
            @ApiResponse(responseCode = "401", description = "Sin sesión"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso, o un veterinario que no atiende esa cita"),
            @ApiResponse(responseCode = "404", description = "Cita o producto inexistente"),
            @ApiResponse(responseCode = "409", description = "La cita no está EN_ATENCION, ya tiene consulta, o no hay stock suficiente")
    })
    public ResponseEntity<ConsultaSoapResponseDTO> guardar(@Valid @RequestBody ConsultaSoapRequestDTO dto,
                                                           Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(consultaService.guardar(dto, authentication));
    }
}
