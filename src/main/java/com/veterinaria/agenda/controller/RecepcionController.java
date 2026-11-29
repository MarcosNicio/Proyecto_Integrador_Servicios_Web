package com.veterinaria.agenda.controller;

import com.veterinaria.agenda.dto.ActualizarNotasCitaRequestDTO;
import com.veterinaria.agenda.dto.AsignarConsultorioRequestDTO;
import com.veterinaria.agenda.dto.CancelarCitaRequestDTO;
import com.veterinaria.agenda.dto.CitaRecepcionResponseDTO;
import com.veterinaria.agenda.dto.IniciarAtencionRequestDTO;
import com.veterinaria.agenda.dto.TableroRecepcionResponseDTO;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.service.RecepcionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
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

    // ENDPOINTS DE GESTIÓN - MÁQUINA DE ESTADOS, CONSULTORIO Y NOTAS

    // Registra la llegada del cliente y su mascota a recepción (check-in): PENDIENTE -> EN_SALA_ESPERA.
    @PatchMapping("/citas/{idCita}/llegada")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Marcar llegada del paciente (check-in)",
            description = "Cambia el estado de la cita de PENDIENTE a EN_SALA_ESPERA y registra horaLlegada con la hora actual. Requiere rol ADMIN o CAJERO."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Llegada registrada; paciente en sala de espera"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO"),
            @ApiResponse(responseCode = "404", description = "Cita no encontrada"),
            @ApiResponse(responseCode = "409", description = "Transición inválida: la cita no está en estado PENDIENTE")
    })
    public ResponseEntity<CitaRecepcionResponseDTO> marcarLlegada(
            @Parameter(description = "Identificador único de la cita", example = "12")
            @PathVariable Integer idCita) {
        return ResponseEntity.ok(recepcionService.marcarLlegada(idCita));
    }

    // Pasa un paciente de sala de espera a consultorio: EN_SALA_ESPERA -> EN_ATENCION.
    // Acepta un cuerpo opcional con idConsultorio para asignar o confirmar el consultorio en el mismo paso.
    @PatchMapping("/citas/{idCita}/atencion")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO', 'VETERINARIO')")
    @Operation(
            summary = "Iniciar atención clínica en consultorio",
            description = "Cambia el estado de la cita de EN_SALA_ESPERA a EN_ATENCION. Opcionalmente permite asignar consultorio. Si el usuario es VETERINARIO, solo aplica sobre sus citas asignadas."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Atención iniciada correctamente"),
            @ApiResponse(responseCode = "400", description = "Consultorio inválido, inactivo, incompatible o faltante para un servicio que lo requiere"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado o veterinario intentando iniciar una cita que no le pertenece"),
            @ApiResponse(responseCode = "404", description = "Cita o consultorio no encontrado"),
            @ApiResponse(responseCode = "409", description = "Transición inválida, traslape de consultorio o veterinario/consultorio ya en atención")
    })
    public ResponseEntity<CitaRecepcionResponseDTO> iniciarAtencion(
            @Parameter(description = "Identificador único de la cita", example = "12")
            @PathVariable Integer idCita,
            @Valid @RequestBody(required = false) IniciarAtencionRequestDTO dto,
            Authentication authentication) {
        return ResponseEntity.ok(recepcionService.iniciarAtencion(idCita, dto, authentication));
    }

    // Marca una cita como NO_SHOW cuando el cliente no se presentó tras la hora de inicio, liberando el horario.
    @PatchMapping("/citas/{idCita}/no-show")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Marcar cita como no presentado (NO_SHOW)",
            description = "Cambia el estado de la cita de PENDIENTE a NO_SHOW y libera el horario. Solo está permitido si ya pasó la hora programada de inicio. Requiere rol ADMIN o CAJERO."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cita marcada como NO_SHOW correctamente"),
            @ApiResponse(responseCode = "400", description = "No se puede marcar NO_SHOW antes de la hora programada de inicio"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO"),
            @ApiResponse(responseCode = "404", description = "Cita no encontrada"),
            @ApiResponse(responseCode = "409", description = "Transición inválida: la cita no está en estado PENDIENTE")
    })
    public ResponseEntity<CitaRecepcionResponseDTO> marcarNoShow(
            @Parameter(description = "Identificador único de la cita", example = "12")
            @PathVariable Integer idCita) {
        return ResponseEntity.ok(recepcionService.marcarNoShow(idCita));
    }

    // Cancela una cita registrando obligatoriamente el motivo en motivo_cancelacion y liberando el horario.
    @PatchMapping("/citas/{idCita}/cancelar")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO', 'CLIENTE')")
    @Operation(
            summary = "Cancelar una cita con motivo obligatorio",
            description = "Cambia el estado a CANCELADA registrando motivo_cancelacion. ADMIN y CAJERO pueden cancelar desde PENDIENTE o EN_SALA_ESPERA; CLIENTE solo sus citas propias en PENDIENTE."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cita cancelada correctamente"),
            @ApiResponse(responseCode = "400", description = "Motivo de cancelación ausente, vacío o mayor a 255 caracteres"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado o cliente intentando cancelar la cita de otro propietario"),
            @ApiResponse(responseCode = "404", description = "Cita no encontrada"),
            @ApiResponse(responseCode = "409", description = "No se puede cancelar la cita desde su estado actual")
    })
    public ResponseEntity<CitaRecepcionResponseDTO> cancelarCita(
            @Parameter(description = "Identificador único de la cita", example = "12")
            @PathVariable Integer idCita,
            @Valid @RequestBody CancelarCitaRequestDTO dto,
            Authentication authentication) {
        return ResponseEntity.ok(recepcionService.cancelarCita(idCita, dto, authentication));
    }

    // Asigna o cambia el consultorio físico de una cita activa (PENDIENTE, EN_SALA_ESPERA o EN_ATENCION).
    @PatchMapping("/citas/{idCita}/consultorio")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Asignar o cambiar consultorio de una cita",
            description = "Asigna un consultorio activo y compatible con el servicio de la cita, validando que no exista traslape horario ni otro paciente atendiéndose en ese consultorio. Requiere rol ADMIN o CAJERO."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consultorio asignado correctamente"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos, consultorio desactivado o incompatible con el servicio"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO"),
            @ApiResponse(responseCode = "404", description = "Cita o consultorio no encontrado"),
            @ApiResponse(responseCode = "409", description = "Cita en estado terminal o consultorio ocupado en ese horario")
    })
    public ResponseEntity<CitaRecepcionResponseDTO> asignarConsultorio(
            @Parameter(description = "Identificador único de la cita", example = "12")
            @PathVariable Integer idCita,
            @Valid @RequestBody AsignarConsultorioRequestDTO dto) {
        return ResponseEntity.ok(recepcionService.asignarConsultorio(idCita, dto));
    }

    // Actualiza las notas operativas de una cita no terminal.
    @PatchMapping("/citas/{idCita}/notas")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO', 'VETERINARIO')")
    @Operation(
            summary = "Actualizar notas operativas de una cita",
            description = "Actualiza o limpia las notas de recepción de una cita no terminal. Si el usuario es VETERINARIO, solo puede editar sus propias citas asignadas."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notas actualizadas correctamente"),
            @ApiResponse(responseCode = "400", description = "Notas exceden el límite de 2000 caracteres"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o inválido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado o veterinario intentando editar una cita ajena"),
            @ApiResponse(responseCode = "404", description = "Cita no encontrada"),
            @ApiResponse(responseCode = "409", description = "No se pueden modificar notas de una cita en estado terminal")
    })
    public ResponseEntity<CitaRecepcionResponseDTO> actualizarNotas(
            @Parameter(description = "Identificador único de la cita", example = "12")
            @PathVariable Integer idCita,
            @Valid @RequestBody ActualizarNotasCitaRequestDTO dto,
            Authentication authentication) {
        return ResponseEntity.ok(recepcionService.actualizarNotas(idCita, dto, authentication));
    }
}
