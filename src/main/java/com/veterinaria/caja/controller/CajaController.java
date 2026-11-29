package com.veterinaria.caja.controller;

import com.veterinaria.caja.dto.OrdenCobroResponseDTO;
import com.veterinaria.caja.dto.ReciboPagoResponseDTO;
import com.veterinaria.caja.dto.ResumenCajaDiariaResponseDTO;
import com.veterinaria.caja.entity.EstadoOrden;
import com.veterinaria.caja.service.CajaConsultaService;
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

// Controlador REST para el modulo de cobros y caja (/api/caja).
// Expone las consultas de ordenes, bandeja de cuentas pendientes, historial propio del cliente,
// detalle y comprobante de pago con control de pertenencia y el corte/resumen diario de ingresos.
@RestController
@RequestMapping("/api/caja")
@RequiredArgsConstructor
@Tag(name = "Caja y Cobros", description = "Pre-cuentas, ventas de tienda, cobros mixtos, recibos y corte diario de caja")
public class CajaController {

    // Servicio de consultas de solo lectura para listados, recibo y resumen diario de caja
    private final CajaConsultaService cajaConsultaService;

    // ENDPOINTS DE CONSULTA - ORDENES, PENDIENTES, RESUMEN DIARIO, MIS ORDENES, DETALLE Y RECIBO

    // Lista ordenes de cobro con filtros opcionales combinables (estado, cliente y rango de fechas).
    // Valida que la fecha inicial no sea posterior a la fecha final.
    @GetMapping("/ordenes")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Listar o filtrar ordenes de cobro",
            description = "Consulta el historial de ordenes de caja permitiendo filtrar por estado, cliente y rango de fechas (desde/hasta inclusive), ordenadas de la mas reciente a la mas antigua."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Listado de ordenes obtenido correctamente"),
            @ApiResponse(responseCode = "400", description = "Parametro o rango de fechas invalido"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO")
    })
    public ResponseEntity<List<OrdenCobroResponseDTO>> listarOrdenes(
            @Parameter(description = "Filtro opcional por estado de la orden", example = "PENDIENTE_COBRO")
            @RequestParam(required = false) EstadoOrden estado,
            @Parameter(description = "Filtro opcional por identificador de cliente", example = "3")
            @RequestParam(required = false) Integer idCliente,
            @Parameter(description = "Fecha inicial del rango inclusive en formato ISO (yyyy-MM-dd)", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @Parameter(description = "Fecha final del rango inclusive en formato ISO (yyyy-MM-dd)", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(cajaConsultaService.listarOrdenes(estado, idCliente, desde, hasta));
    }

    // Lista la bandeja operativa de cuentas por cobrar actualmente en estado PENDIENTE_COBRO.
    @GetMapping("/ordenes/pendientes")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Consultar bandeja de ordenes pendientes de cobro",
            description = "Devuelve todas las ordenes en estado PENDIENTE_COBRO (pre-cuentas de consulta y ventas de mostrador) ordenadas de la mas reciente a la mas antigua."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Bandeja de ordenes pendientes obtenida correctamente"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO")
    })
    public ResponseEntity<List<OrdenCobroResponseDTO>> listarOrdenesPendientes() {
        return ResponseEntity.ok(cajaConsultaService.listarOrdenesPendientes());
    }

    // Obtiene el corte/resumen financiero diario desglosado por metodo de pago (por defecto hoy).
    @GetMapping("/resumen-diario")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Obtener resumen y corte diario de caja",
            description = "Calcula el total recaudado en la fecha indicada (por defecto hoy) desglosado en EFECTIVO, TARJETA y TRANSFERENCIA, junto con la cantidad de pagos y ordenes liquidadas/pendientes."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resumen diario obtenido correctamente"),
            @ApiResponse(responseCode = "400", description = "Formato de fecha invalido"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO")
    })
    public ResponseEntity<ResumenCajaDiariaResponseDTO> obtenerResumenDiario(
            @Parameter(description = "Fecha del corte en formato ISO (yyyy-MM-dd); por defecto hoy", example = "2026-11-29")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return ResponseEntity.ok(cajaConsultaService.obtenerResumenDiario(fecha));
    }

    // Lista el historial de ordenes y pagos del cliente autenticado (resuelto exclusivamente desde JWT).
    @GetMapping("/mis-ordenes")
    @PreAuthorize("hasRole('CLIENTE')")
    @Operation(
            summary = "Consultar mis ordenes de cobro (portal del cliente)",
            description = "Devuelve el historial de ordenes y pagos pertenecientes al cliente autenticado, identificado exclusivamente mediante su token JWT."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Historial de ordenes del cliente obtenido correctamente"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol CLIENTE"),
            @ApiResponse(responseCode = "404", description = "La cuenta autenticada no tiene perfil de cliente asociado")
    })
    public ResponseEntity<List<OrdenCobroResponseDTO>> listarMisOrdenes(Authentication authentication) {
        return ResponseEntity.ok(cajaConsultaService.listarMisOrdenes(authentication));
    }

    // Obtiene el detalle completo de una orden por su identificador validando pertenencia cuando el rol es CLIENTE.
    @GetMapping("/ordenes/{idOrden}")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Obtener detalle de una orden de cobro por ID",
            description = "Devuelve cabecera, totales, saldo pendiente, detalles congelados y pagos de la orden. Si el usuario autenticado es CLIENTE, solo puede consultar sus propias ordenes."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Detalle de la orden obtenido correctamente"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: la orden pertenece a otro cliente"),
            @ApiResponse(responseCode = "404", description = "Orden de cobro no encontrada")
    })
    public ResponseEntity<OrdenCobroResponseDTO> obtenerDetallePorId(
            @Parameter(description = "Identificador unico de la orden de cobro", example = "4")
            @PathVariable Integer idOrden,
            Authentication authentication) {
        return ResponseEntity.ok(cajaConsultaService.obtenerDetallePorId(idOrden, authentication));
    }

    // Obtiene el comprobante/recibo oficial de una orden liquidada (PAGADA) validando pertenencia cuando el rol es CLIENTE.
    @GetMapping("/ordenes/{idOrden}/recibo")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Obtener recibo de pago de una orden liquidada",
            description = "Devuelve el comprobante estructurado con datos del cliente, partidas congeladas y folios de pago. Solo disponible para ordenes en estado PAGADA; para CLIENTE valida pertenencia."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recibo de pago obtenido correctamente"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: el recibo pertenece a otro cliente"),
            @ApiResponse(responseCode = "404", description = "Orden de cobro no encontrada"),
            @ApiResponse(responseCode = "409", description = "La orden aun no esta liquidada (estado distinto a PAGADA)")
    })
    public ResponseEntity<ReciboPagoResponseDTO> obtenerRecibo(
            @Parameter(description = "Identificador unico de la orden liquidada", example = "4")
            @PathVariable Integer idOrden,
            Authentication authentication) {
        return ResponseEntity.ok(cajaConsultaService.obtenerRecibo(idOrden, authentication));
    }
}
