package com.veterinaria.notificaciones.controller;

import com.veterinaria.notificaciones.dto.NotificacionResponseDTO;
import com.veterinaria.notificaciones.dto.ProgramarNotificacionRequestDTO;
import com.veterinaria.notificaciones.dto.ResumenEjecucionRecordatoriosDTO;
import com.veterinaria.notificaciones.entity.CanalNotificacion;
import com.veterinaria.notificaciones.entity.EstadoNotificacion;
import com.veterinaria.notificaciones.entity.TipoNotificacion;
import com.veterinaria.notificaciones.scheduler.RecordatorioScheduler;
import com.veterinaria.notificaciones.service.NotificacionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Controlador REST del modulo de notificaciones y recordatorios (/api/notificaciones).
// Expone la bandeja IN_APP del usuario autenticado (campana y centro de notificaciones),
// la bitacora administrativa multicanal, la programacion manual y el disparo bajo demanda del scheduler.
@RestController
@RequestMapping("/api/notificaciones")
@RequiredArgsConstructor
@Tag(name = "Notificaciones", description = "Centro de notificaciones IN_APP, bitacora multicanal y tareas programadas de recordatorios")
public class NotificacionController {

    // Servicio principal de logica de negocio para emision, cola y consulta de notificaciones
    private final NotificacionService notificacionService;

    // Componente scheduler para ejecutar bajo demanda los barridos de recordatorios y cola pendiente
    private final RecordatorioScheduler recordatorioScheduler;

    // Lista exclusivamente las notificaciones visibles en el portal (canal = IN_APP y estado = ENVIADA)
    // del usuario autenticado resuelto desde el JWT, enriquecidas con titulo, categoria y destino.
    @GetMapping("/mis-notificaciones")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Consultar mis notificaciones del portal",
            description = "Devuelve unicamente los avisos IN_APP en estado ENVIADA del usuario autenticado, ordenados por fecha de envio descendente, con titulo, categoria y ruta destino listos para el Frontend."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notificaciones del usuario obtenidas correctamente"),
            @ApiResponse(responseCode = "400", description = "Filtro de categoria o tipo invalido"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido")
    })
    public ResponseEntity<List<NotificacionResponseDTO>> listarMisNotificaciones(
            @Parameter(description = "Filtro opcional por tipo oficial de notificacion", example = "CONFIRMACION_CITA")
            @RequestParam(required = false) TipoNotificacion tipo,
            @Parameter(description = "Filtro opcional por categoria de pestana (CITAS, VACUNAS o PAGOS)", example = "CITAS")
            @RequestParam(required = false) String categoria,
            Authentication authentication) {
        return ResponseEntity.ok(notificacionService.listarMisNotificaciones(tipo, categoria, authentication));
    }

    // Lista la bitacora completa de notificaciones en todos los canales y estados para auditoria administrativa.
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Listar bitacora completa de notificaciones",
            description = "Consulta administrativa de todas las notificaciones registradas en cualquier canal (IN_APP, EMAIL, PUSH, WHATSAPP) y estado (PENDIENTE, ENVIADA, FALLIDA), con filtros opcionales combinables."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Bitacora de notificaciones obtenida correctamente"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN")
    })
    public ResponseEntity<List<NotificacionResponseDTO>> listarTodas(
            @Parameter(description = "Filtro opcional por identificador de usuario", example = "4")
            @RequestParam(required = false) Integer idUsuario,
            @Parameter(description = "Filtro opcional por tipo de notificacion", example = "RECORDATORIO_24H")
            @RequestParam(required = false) TipoNotificacion tipo,
            @Parameter(description = "Filtro opcional por canal de entrega", example = "EMAIL")
            @RequestParam(required = false) CanalNotificacion canal,
            @Parameter(description = "Filtro opcional por estado de entrega", example = "ENVIADA")
            @RequestParam(required = false) EstadoNotificacion estado) {
        return ResponseEntity.ok(notificacionService.listarTodas(idUsuario, tipo, canal, estado));
    }

    // Crea una notificacion manual de envio inmediato o encolada en estado PENDIENTE para una fecha futura.
    @PostMapping("/programar")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Emitir o programar una notificacion",
            description = "Registra una notificacion para un usuario activo. Si fechaProgramada es futura queda en cola PENDIENTE; si se omite o ya vencio, se despacha de inmediato."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Notificacion creada o programada correctamente"),
            @ApiResponse(responseCode = "400", description = "Datos invalidos o usuario destinatario inactivo"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN"),
            @ApiResponse(responseCode = "404", description = "Usuario destinatario no encontrado")
    })
    public ResponseEntity<NotificacionResponseDTO> programarNotificacion(
            @Valid @RequestBody ProgramarNotificacionRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(notificacionService.programarNotificacion(dto));
    }

    // Ejecuta manualmente el barrido de recordatorios de citas (24h), alertas de vacunas y cola PENDIENTE.
    @PostMapping("/ejecutar-recordatorios")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Ejecutar barrido de recordatorios y cola pendiente",
            description = "Dispara bajo demanda las tareas de RecordatorioScheduler: recordatorios de citas PENDIENTE en las proximas 24 horas, alertas de vacunas proximas o recien vencidas y despacho de la cola PENDIENTE."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ejecucion completada con resumen de avisos generados y procesados"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN")
    })
    public ResponseEntity<ResumenEjecucionRecordatoriosDTO> ejecutarRecordatorios() {
        return ResponseEntity.ok(recordatorioScheduler.ejecutarTodoBajoDemanda());
    }
}
