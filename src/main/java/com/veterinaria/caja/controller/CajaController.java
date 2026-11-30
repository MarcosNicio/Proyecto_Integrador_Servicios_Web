package com.veterinaria.caja.controller;

import com.veterinaria.caja.dto.AgregarDetalleOrdenRequestDTO;
import com.veterinaria.caja.dto.CobrarOrdenRequestDTO;
import com.veterinaria.caja.dto.CrearOrdenTiendaRequestDTO;
import com.veterinaria.caja.dto.CrearPreCuentaConsultaDTO;
import com.veterinaria.caja.dto.OrdenCobroResponseDTO;
import com.veterinaria.caja.dto.ReciboPagoResponseDTO;
import com.veterinaria.caja.dto.ResumenCajaDiariaResponseDTO;
import com.veterinaria.caja.entity.EstadoOrden;
import com.veterinaria.caja.service.CajaCobroService;
import com.veterinaria.caja.service.CajaConsultaService;
import com.veterinaria.caja.service.CajaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// Controlador REST para el modulo de cobros y caja (/api/caja).
// Expone consultas de ordenes, bandeja de cuentas pendientes, historial propio del cliente,
// detalle y comprobante de pago, resumen diario, creacion de pre-cuentas y ventas de tienda,
// gestion de detalles congelados, cobros mixtos y cancelacion de ordenes.
@RestController
@RequestMapping("/api/caja")
@RequiredArgsConstructor
@Tag(name = "Caja y Cobros", description = "Pre-cuentas, ventas de tienda, cobros mixtos, recibos y corte diario de caja")
public class CajaController {

    // Servicio de consultas de solo lectura para listados, recibo y resumen diario de caja
    private final CajaConsultaService cajaConsultaService;

    // Servicio de creacion de pre-cuentas, ventas de tienda y gestion de detalles con snapshots
    private final CajaService cajaService;

    // Servicio especializado en cobros mixtos, salida de inventario por venta y cancelacion de ordenes
    private final CajaCobroService cajaCobroService;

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

    // ENDPOINTS DE MUTACION - CREAR ORDENES, GESTIONAR DETALLES, COBRAR Y CANCELAR

    // Crea una orden de venta directa de tienda en mostrador (sin cita asociada) en estado PENDIENTE_COBRO.
    @PostMapping("/ordenes")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Crear orden de venta directa de tienda",
            description = "Crea una nueva orden de mostrador (idCita = null) en estado PENDIENTE_COBRO validando cliente, productos activos y stock disponible sin descontar inventario aun."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Orden de tienda creada correctamente"),
            @ApiResponse(responseCode = "400", description = "Datos invalidos o producto inactivo"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO"),
            @ApiResponse(responseCode = "404", description = "Cliente o producto no encontrado"),
            @ApiResponse(responseCode = "409", description = "Stock insuficiente para alguno de los productos solicitados")
    })
    public ResponseEntity<OrdenCobroResponseDTO> crearOrdenTienda(
            @Valid @RequestBody CrearOrdenTiendaRequestDTO dto,
            Authentication authentication) {
        OrdenCobroResponseDTO ordenCreada = cajaService.crearOrdenTienda(dto, authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ordenCreada);
    }

    // Endpoint auxiliar para generar una pre-cuenta en PENDIENTE_COBRO a partir de una cita atendida.
    @PostMapping("/ordenes/pre-cuenta")
    @PreAuthorize("hasAnyRole('ADMIN', 'VETERINARIO', 'CAJERO')")
    @Operation(
            summary = "Crear pre-cuenta de cobro desde una cita atendida",
            description = "Genera una orden PENDIENTE_COBRO vinculada a una cita en estado EN_ATENCION o COMPLETADA, congelando precios de servicios (con tarifa dinamica cuando aplica) e insumos clinicos."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Pre-cuenta creada correctamente"),
            @ApiResponse(responseCode = "400", description = "Datos de solicitud invalidos o concepto inactivo"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN, VETERINARIO o CAJERO"),
            @ApiResponse(responseCode = "404", description = "Cita, servicio o producto no encontrado"),
            @ApiResponse(responseCode = "409", description = "Estado de cita invalido o ya existe una orden activa/pagada para la cita")
    })
    public ResponseEntity<OrdenCobroResponseDTO> crearPreCuentaDesdeConsulta(
            @Valid @RequestBody CrearPreCuentaConsultaDTO dto) {
        OrdenCobroResponseDTO preCuenta = cajaService.crearPreCuentaDesdeConsulta(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(preCuenta);
    }

    // Agrega un renglon adicional (servicio, insumo clinico o producto de tienda) a una orden PENDIENTE_COBRO sin pagos.
    @PostMapping("/ordenes/{idOrden}/detalles")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Agregar un renglon de detalle a una orden pendiente",
            description = "Agrega un servicio, insumo clinico o producto de tienda a una orden PENDIENTE_COBRO sin abonos previos, congela el snapshot de precio y recalcula subtotal, impuestos y total."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Detalle agregado y totales recalculados correctamente"),
            @ApiResponse(responseCode = "400", description = "Datos invalidos o concepto inactivo"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO"),
            @ApiResponse(responseCode = "404", description = "Orden, servicio o producto no encontrado"),
            @ApiResponse(responseCode = "409", description = "Orden no editable (estado distinto a PENDIENTE_COBRO o con pagos previos) o stock insuficiente")
    })
    public ResponseEntity<OrdenCobroResponseDTO> agregarDetalle(
            @Parameter(description = "Identificador unico de la orden de cobro", example = "4")
            @PathVariable Integer idOrden,
            @Valid @RequestBody AgregarDetalleOrdenRequestDTO dto) {
        return ResponseEntity.ok(cajaService.agregarDetalle(idOrden, dto));
    }

    // Elimina un renglon de una orden PENDIENTE_COBRO sin pagos previos recalculando los totales de cabecera.
    @DeleteMapping("/ordenes/{idOrden}/detalles/{idDetalle}")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Eliminar un renglon de detalle de una orden pendiente",
            description = "Quita un detalle de una orden PENDIENTE_COBRO sin pagos previos siempre que quede al menos un renglon en la orden, recalculando subtotal, impuestos y total."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Detalle eliminado y totales recalculados correctamente"),
            @ApiResponse(responseCode = "400", description = "No se puede dejar la orden sin detalles"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO"),
            @ApiResponse(responseCode = "404", description = "Orden o detalle no encontrado dentro de la orden"),
            @ApiResponse(responseCode = "409", description = "Orden no editable (estado distinto a PENDIENTE_COBRO o con pagos previos)")
    })
    public ResponseEntity<OrdenCobroResponseDTO> eliminarDetalle(
            @Parameter(description = "Identificador unico de la orden de cobro", example = "4")
            @PathVariable Integer idOrden,
            @Parameter(description = "Identificador unico del detalle a eliminar", example = "15")
            @PathVariable Integer idDetalle) {
        return ResponseEntity.ok(cajaService.eliminarDetalle(idOrden, idDetalle));
    }

    // Registra uno o varios pagos (pago simple, parcial o mixto) sobre una orden PENDIENTE_COBRO.
    // Al liquidarse el 100% del total, transiciona a PAGADA y descuenta stock de PRODUCTO_TIENDA via SALIDA_VENTA.
    @PostMapping("/ordenes/{idOrden}/cobrar")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Registrar cobro simple, parcial o mixto de una orden",
            description = "Aplica una o varias partidas de pago (EFECTIVO, TARJETA, TRANSFERENCIA) emitiendo folios unicos. Impide sobrepago y, al completar el total, pasa la orden a PAGADA y descuenta stock de PRODUCTO_TIENDA."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pago(s) registrado(s) correctamente"),
            @ApiResponse(responseCode = "400", description = "Datos invalidos o el monto enviado excede el saldo pendiente"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO"),
            @ApiResponse(responseCode = "404", description = "Orden de cobro no encontrada"),
            @ApiResponse(responseCode = "409", description = "Orden en estado terminal o stock insuficiente al liquidar productos de tienda")
    })
    public ResponseEntity<OrdenCobroResponseDTO> cobrarOrden(
            @Parameter(description = "Identificador unico de la orden de cobro", example = "4")
            @PathVariable Integer idOrden,
            @Valid @RequestBody CobrarOrdenRequestDTO dto,
            Authentication authentication) {
        return ResponseEntity.ok(cajaCobroService.cobrarOrden(idOrden, dto, authentication));
    }

    // Cancela una orden en estado PENDIENTE_COBRO siempre que no tenga pagos registrados.
    @PatchMapping("/ordenes/{idOrden}/cancelar")
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO')")
    @Operation(
            summary = "Cancelar una orden pendiente de cobro",
            description = "Cambia el estado de una orden de PENDIENTE_COBRO a CANCELADA unicamente si no tiene pagos registrados. Si provenia de una cita, habilita emitir una nueva pre-cuenta."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orden cancelada correctamente"),
            @ApiResponse(responseCode = "401", description = "Token JWT ausente o invalido"),
            @ApiResponse(responseCode = "403", description = "Acceso denegado: requiere rol ADMIN o CAJERO"),
            @ApiResponse(responseCode = "404", description = "Orden de cobro no encontrada"),
            @ApiResponse(responseCode = "409", description = "La orden ya esta PAGADA, ya esta CANCELADA o tiene pagos registrados")
    })
    public ResponseEntity<OrdenCobroResponseDTO> cancelarOrden(
            @Parameter(description = "Identificador unico de la orden de cobro", example = "4")
            @PathVariable Integer idOrden) {
        return ResponseEntity.ok(cajaCobroService.cancelarOrden(idOrden));
    }
}
