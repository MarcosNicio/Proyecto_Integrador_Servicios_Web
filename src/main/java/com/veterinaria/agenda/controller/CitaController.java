package com.veterinaria.agenda.controller;

import com.veterinaria.agenda.dto.CitaRecepcionResponseDTO;
import com.veterinaria.agenda.dto.CitaRequestDTO;
import com.veterinaria.agenda.dto.ReagendarCitaRequestDTO;
import com.veterinaria.agenda.service.CitaService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Agendado de citas. El cliente agenda a sus propias mascotas; el administrador y el cajero agendan
 * a nombre de cualquier cliente. Los cambios de estado, la cancelación y la consulta de la agenda
 * están en {@code /api/recepcion}.
 */
@RestController
@RequestMapping("/api/citas")
@RequiredArgsConstructor
@Tag(name = "Agenda", description = "Disponibilidad de horarios y agendamiento de citas")
public class CitaController {

    private final CitaService citaService;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO', 'CLIENTE')")
    @Operation(summary = "Agendar una cita",
            description = "Crea la cita en estado PENDIENTE. Vuelve a comprobar que el horario sigue libre, "
                    + "asigna el primer consultorio libre del tipo que pide el servicio y calcula el costo "
                    + "estimado con la especie y el peso de la mascota (sin peso, el precio base).")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Cita creada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos, fecha pasada, mascota/servicio/veterinario inactivo o persona que no es veterinario"),
            @ApiResponse(responseCode = "401", description = "Sin sesión"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso, o un cliente intentando agendar una mascota ajena"),
            @ApiResponse(responseCode = "404", description = "Mascota, servicio o veterinario inexistente"),
            @ApiResponse(responseCode = "409", description = "El horario ya no está disponible o no hay consultorio libre")
    })
    public ResponseEntity<CitaRecepcionResponseDTO> agendar(@Valid @RequestBody CitaRequestDTO dto,
                                                            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(citaService.agendar(dto, authentication));
    }

    @PutMapping("/{idCita}/reagendar")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO', 'CLIENTE')")
    @Operation(summary = "Reagendar una cita pendiente",
            description = "Mueve la cita a otro horario y, si se indica, a otro veterinario. Solo citas PENDIENTE. "
                    + "La cita no choca con su propio horario actual y conserva su consultorio si sigue libre; "
                    + "el servicio, la mascota y el costo no cambian. El cliente solo reagenda citas de sus mascotas.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cita reagendada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos, fecha pasada o persona que no es veterinario"),
            @ApiResponse(responseCode = "401", description = "Sin sesión"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso, o un cliente con una cita ajena"),
            @ApiResponse(responseCode = "404", description = "Cita o veterinario inexistente"),
            @ApiResponse(responseCode = "409", description = "La cita no está pendiente, el horario no está disponible o no hay consultorio libre")
    })
    public ResponseEntity<CitaRecepcionResponseDTO> reagendar(@PathVariable Integer idCita,
                                                              @Valid @RequestBody ReagendarCitaRequestDTO dto,
                                                              Authentication authentication) {
        return ResponseEntity.ok(citaService.reagendar(idCita, dto, authentication));
    }
}
