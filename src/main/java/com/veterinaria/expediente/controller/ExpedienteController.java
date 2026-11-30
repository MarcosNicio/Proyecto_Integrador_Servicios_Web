package com.veterinaria.expediente.controller;

import com.veterinaria.expediente.dto.ExpedienteMascotaResponseDTO;
import com.veterinaria.expediente.service.ExpedienteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Historial clínico de una mascota. Lo ven el veterinario y el administrador de cualquier mascota, y el
 * cliente solo el de las suyas. El cajero no (es información clínica).
 */
@RestController
@RequestMapping("/api/expediente")
@RequiredArgsConstructor
@Tag(name = "Expediente clínico", description = "Consultas SOAP, recetas, carnet de vacunación e historial")
public class ExpedienteController {

    private final ExpedienteService expedienteService;

    @GetMapping("/mascota/{idMascota}")
    @PreAuthorize("hasAnyRole('ADMIN', 'VETERINARIO', 'CLIENTE')")
    @Operation(summary = "Historial clínico completo de una mascota",
            description = "Datos de la mascota, antecedentes, consultas SOAP con sus recetas, carnet de vacunación "
                    + "completo y curva de peso. Un cliente solo consulta las mascotas suyas.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Historial obtenido (las listas pueden venir vacías)"),
            @ApiResponse(responseCode = "401", description = "Sin sesión"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso (cajero) o mascota de otro cliente"),
            @ApiResponse(responseCode = "404", description = "Mascota inexistente")
    })
    public ResponseEntity<ExpedienteMascotaResponseDTO> historial(@PathVariable Integer idMascota) {
        return ResponseEntity.ok(expedienteService.obtenerPorMascota(idMascota));
    }
}
