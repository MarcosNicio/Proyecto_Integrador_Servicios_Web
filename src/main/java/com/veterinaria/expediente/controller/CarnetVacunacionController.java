package com.veterinaria.expediente.controller;

import com.veterinaria.expediente.dto.CarnetRequestDTO;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO.AplicacionResponse;
import com.veterinaria.expediente.service.CarnetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Carnet de vacunación. Lo registra el veterinario (o el administrador); lo consultan ellos y el dueño de la mascota.
 */
@RestController
@RequestMapping("/api/carnet-vacunacion")
@RequiredArgsConstructor
@Tag(name = "Expediente clínico", description = "Consultas SOAP, recetas, carnet de vacunación e historial")
public class CarnetVacunacionController {

    private final CarnetService carnetService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'VETERINARIO')")
    @Operation(summary = "Registrar una vacuna o desparasitación",
            description = "Para aplicaciones fuera de una consulta, o ligadas a una consulta ya guardada. No descuenta "
                    + "inventario. Las aplicaciones hechas dentro de una consulta se registran con POST /api/consultas-soap.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Registro creado"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos, mascota de baja, fecha futura o próxima dosis no posterior, o consulta de otra mascota"),
            @ApiResponse(responseCode = "401", description = "Sin sesión"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso"),
            @ApiResponse(responseCode = "404", description = "Mascota, consulta o producto inexistente")
    })
    public ResponseEntity<AplicacionResponse> registrar(@Valid @RequestBody CarnetRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(carnetService.registrar(dto));
    }

    @GetMapping("/mascota/{idMascota}")
    @PreAuthorize("hasAnyRole('ADMIN', 'VETERINARIO', 'CLIENTE')")
    @Operation(summary = "Carnet de vacunación de una mascota",
            description = "De la aplicación más reciente a la más antigua. Un cliente solo consulta las mascotas suyas.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Carnet obtenido (puede venir vacío)"),
            @ApiResponse(responseCode = "401", description = "Sin sesión"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso (cajero) o mascota de otro cliente"),
            @ApiResponse(responseCode = "404", description = "Mascota inexistente")
    })
    public ResponseEntity<List<AplicacionResponse>> carnet(@PathVariable Integer idMascota) {
        return ResponseEntity.ok(carnetService.listarPorMascota(idMascota));
    }
}
