package com.veterinaria.agenda.controller;

import com.veterinaria.agenda.dto.CitaRecepcionResponseDTO;
import com.veterinaria.agenda.dto.TableroRecepcionResponseDTO;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.service.RecepcionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// Controlador REST para el módulo de recepción y sala de espera (/api/recepcion).
// Expone el tablero diario, la cola de sala de espera ordenada por llegada, listados filtrados,
// consultas por rol y las transiciones operativas sobre la tabla CITAS.
@RestController
@RequestMapping("/api/recepcion")
@RequiredArgsConstructor
@Tag(name = "Recepción", description = "Tablero diario de citas, sala de espera y máquina de estados operativa")
public class RecepcionController {

    // Servicio de lógica de negocio para las consultas y transiciones de recepción
    private final RecepcionService recepcionService;

    // ENDPOINTS DE CONSULTA - TABLERO, SALA DE ESPERA, LISTADOS Y DETALLE

    // Obtiene el tablero diario de recepción con resumen de contadores por estado y listado cronológico.
    // Si no se envía fecha, consulta la jornada actual. Permite filtrar opcionalmente por veterinario.
    @GetMapping("/tablero")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO', 'VETERINARIO')")
    @Operation(
            summary = "Obtener tablero diario de recepción",
            description = "Devuelve los contadores por estado (PENDIENTE, EN_SALA_ESPERA, EN_ATENCION, COMPLETADA, CANCELADA, NO_SHOW) y la lista ordenada de citas del día. Si no se indica fecha, consulta hoy."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Tablero diario obtenido correctamente"),
            @ApiResponse(responseCode = "400", description = "Formato de parámetro inválido"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN, CAJERO o VETERINARIO")
    })
    public ResponseEntity<TableroRecepcionResponseDTO> obtenerTableroDiario(
            @Parameter(description = "Fecha de la jornada en formato ISO (yyyy-MM-dd); por defecto hoy", example = "2026-11-28")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @Parameter(description = "Identificador opcional del veterinario (id_personal) para filtrar el tablero", example = "2")
            @RequestParam(required = false) Integer idVeterinario) {
        return ResponseEntity.ok(recepcionService.obtenerTableroDiario(fecha, idVeterinario));
    }

    // Lista los pacientes actualmente en sala de espera (EN_SALA_ESPERA) ordenados por hora de llegada ascendente.
    // Permite filtrar opcionalmente por veterinario asignado.
    @GetMapping("/sala-espera")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO', 'VETERINARIO')")
    @Operation(
            summary = "Consultar pacientes en sala de espera",
            description = "Lista las citas actualmente en estado EN_SALA_ESPERA ordenadas por horaLlegada ascendente (quien lleva más tiempo esperando primero)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Listado de sala de espera obtenido correctamente"),
            @ApiResponse(responseCode = "400", description = "Valor de parámetro inválido"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN, CAJERO o VETERINARIO")
    })
    public ResponseEntity<List<CitaRecepcionResponseDTO>> obtenerSalaEspera(
            @Parameter(description = "Identificador opcional del veterinario (id_personal) para filtrar la cola", example = "2")
            @RequestParam(required = false) Integer idVeterinario) {
        return ResponseEntity.ok(recepcionService.obtenerSalaEspera(idVeterinario));
    }

    // Lista citas de recepción con filtros opcionales combinables (fecha exacta o rango, estado, veterinario, consultorio, mascota).
    // Si no se especifica fecha ni entidad, acota automáticamente a la jornada actual.
    @GetMapping("/citas")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO', 'VETERINARIO')")
    @Operation(
            summary = "Listar o filtrar citas en recepción",
            description = "Permite consultar citas por fecha exacta o rango desde/hasta (sin combinarlos) y filtrar por estado, veterinario, consultorio o mascota. Sin parámetros de fecha ni entidad, muestra las citas de hoy."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Listado de citas obtenido correctamente"),
            @ApiResponse(responseCode = "400", description = "Combinación o rango de fechas inválido"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN, CAJERO o VETERINARIO")
    })
    public ResponseEntity<List<CitaRecepcionResponseDTO>> listarCitas(
            @Parameter(description = "Fecha exacta en formato ISO (yyyy-MM-dd); no combinable con desde/hasta", example = "2026-11-28")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @Parameter(description = "Fecha inicial del rango inclusive (yyyy-MM-dd)", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @Parameter(description = "Fecha final del rango inclusive (yyyy-MM-dd)", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @Parameter(description = "Filtro opcional por estado de la cita", example = "EN_SALA_ESPERA")
            @RequestParam(required = false) EstadoCita estado,
            @Parameter(description = "Identificador opcional del veterinario (id_personal)", example = "2")
            @RequestParam(required = false) Integer idVeterinario,
            @Parameter(description = "Identificador opcional del consultorio físico", example = "1")
            @RequestParam(required = false) Integer idConsultorio,
            @Parameter(description = "Identificador opcional de la mascota", example = "5")
            @RequestParam(required = false) Integer idMascota) {
        return ResponseEntity.ok(
                recepcionService.listarCitas(fecha, desde, hasta, estado, idVeterinario, idConsultorio, idMascota)
        );
    }

    // Lista las citas propias del usuario autenticado (CLIENTE ve las de sus mascotas; VETERINARIO ve las asignadas a él).
    @GetMapping("/mis-citas")
    @PreAuthorize("hasAnyRole('CLIENTE', 'VETERINARIO')")
    @Operation(
            summary = "Consultar mis citas según el rol autenticado",
            description = "Si el usuario es CLIENTE devuelve las citas de sus mascotas; si es VETERINARIO devuelve las citas asignadas a su agenda. Admite filtros opcionales por fecha, rango y estado."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Citas propias obtenidas correctamente"),
            @ApiResponse(responseCode = "400", description = "Combinación o rango de fechas inválido"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: solo disponible para CLIENTE y VETERINARIO"),
            @ApiResponse(responseCode = "404", description = "La cuenta no tiene perfil de cliente o personal asociado")
    })
    public ResponseEntity<List<CitaRecepcionResponseDTO>> listarMisCitas(
            @Parameter(description = "Fecha exacta en formato ISO (yyyy-MM-dd); no combinable con desde/hasta", example = "2026-11-28")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @Parameter(description = "Fecha inicial del rango inclusive (yyyy-MM-dd)", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @Parameter(description = "Fecha final del rango inclusive (yyyy-MM-dd)", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @Parameter(description = "Filtro opcional por estado de la cita", example = "PENDIENTE")
            @RequestParam(required = false) EstadoCita estado,
            Authentication authentication) {
        return ResponseEntity.ok(recepcionService.listarMisCitas(fecha, desde, hasta, estado, authentication));
    }

    // Obtiene el detalle completo de una cita por su ID.
    // Los usuarios con rol CLIENTE solo pueden consultar citas pertenecientes a sus propias mascotas.
    @GetMapping("/citas/{idCita}")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Obtener detalle de una cita por ID",
            description = "Consulta la información completa de una cita. Un CLIENTE solo puede ver citas de sus propias mascotas."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Detalle de cita obtenido correctamente"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "El cliente intentó consultar la cita de otro propietario"),
            @ApiResponse(responseCode = "404", description = "Cita no encontrada")
    })
    public ResponseEntity<CitaRecepcionResponseDTO> obtenerDetallePorId(
            @Parameter(description = "Identificador único de la cita", example = "12")
            @PathVariable Integer idCita,
            Authentication authentication) {
        return ResponseEntity.ok(recepcionService.obtenerDetallePorId(idCita, authentication));
    }
}
