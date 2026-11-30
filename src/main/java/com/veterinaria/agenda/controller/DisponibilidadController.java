package com.veterinaria.agenda.controller;

import com.veterinaria.agenda.dto.DisponibilidadResponseDTO;
import com.veterinaria.agenda.service.DisponibilidadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Consulta de horarios libres para agendar citas. Cualquier usuario con sesión puede consultarla
 * (el cliente la usa en el paso de elegir fecha y hora).
 */
@RestController
@RequestMapping("/api/agenda")
@RequiredArgsConstructor
@Tag(name = "Agenda", description = "Disponibilidad de horarios y agendamiento de citas")
public class DisponibilidadController {

    private final DisponibilidadService disponibilidadService;

    @GetMapping("/disponibilidad")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Horarios libres de un veterinario para un servicio",
            description = "Cruza el horario de la clínica, el turno del veterinario, sus bloqueos, sus citas "
                    + "activas y los consultorios libres del tipo que pide el servicio. Cada horario dura lo que "
                    + "el servicio. Si no hay horarios, 'slots' viene vacío y 'motivoSinHorarios' explica por qué.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Horarios calculados (puede ser lista vacía)"),
            @ApiResponse(responseCode = "400", description = "Fecha pasada, parámetros inválidos, persona que no es veterinario o servicio inactivo"),
            @ApiResponse(responseCode = "401", description = "Sin sesión"),
            @ApiResponse(responseCode = "404", description = "Veterinario o servicio inexistente")
    })
    public ResponseEntity<DisponibilidadResponseDTO> disponibilidad(
            @RequestParam Integer veterinarioId,
            @RequestParam Integer servicioId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return ResponseEntity.ok(disponibilidadService.calcular(veterinarioId, servicioId, fecha));
    }
}
