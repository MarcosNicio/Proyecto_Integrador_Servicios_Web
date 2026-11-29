package com.veterinaria.caja.dto;

import com.veterinaria.caja.entity.EstadoOrden;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

// DTO de respuesta principal para una orden de cobro en caja.
// Incluye cabecera, referencias resumidas de cliente/cita/personal, totales financieros,
// saldo pendiente, lista de renglones congelados y pagos aplicados.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Detalle completo de una orden de cobro en caja con sus renglones y pagos")
public class OrdenCobroResponseDTO {

    // Identificador unico de la orden de cobro
    @Schema(description = "Identificador unico de la orden", example = "4")
    private Integer idOrden;

    // Estado actual de la orden (PENDIENTE_COBRO, PAGADA o CANCELADA)
    @Schema(description = "Estado actual de la orden", example = "PENDIENTE_COBRO")
    private EstadoOrden estado;

    // Fecha y hora de creacion de la orden
    @Schema(description = "Fecha y hora de creacion de la orden", example = "2026-11-29T11:45:00")
    private LocalDateTime fechaCreacion;

    // Identificador de la cita clinica de origen (null en ventas directas de tienda)
    @Schema(description = "Identificador de la cita asociada (null en venta de tienda)", example = "12")
    private Integer idCita;

    // Identificador del cliente titular de la orden
    @Schema(description = "Identificador del cliente titular", example = "3")
    private Integer idCliente;

    // Nombre completo del cliente titular
    @Schema(description = "Nombre completo del cliente", example = "Ana Lopez Garcia")
    private String nombreCliente;

    // Telefono de contacto del cliente
    @Schema(description = "Telefono de contacto del cliente", example = "5551234567")
    private String telefonoCliente;

    // Identificador del veterinario que atendio la consulta (null en ventas de tienda)
    @Schema(description = "Identificador del veterinario (null en venta de tienda)", example = "2")
    private Integer idVeterinario;

    // Nombre completo del veterinario que atendio la consulta (null en ventas de tienda)
    @Schema(description = "Nombre completo del veterinario", example = "Laura Zamora")
    private String nombreVeterinario;

    // Identificador del cajero que creo la venta de tienda o registro el cobro (puede ser null)
    @Schema(description = "Identificador del cajero asignado (puede ser null)", example = "5")
    private Integer idCajero;

    // Nombre completo del cajero asignado (puede ser null)
    @Schema(description = "Nombre completo del cajero", example = "Carlos Mendez")
    private String nombreCajero;

    // Suma de los subtotales de todos los detalles antes de impuestos
    @Schema(description = "Subtotal de la orden antes de impuestos", example = "350.00")
    private BigDecimal subtotal;

    // Impuestos calculados segun la tasa configurada en caja
    @Schema(description = "Impuestos calculados sobre el subtotal", example = "56.00")
    private BigDecimal impuestos;

    // Monto total final a cobrar (subtotal + impuestos)
    @Schema(description = "Total final de la orden", example = "406.00")
    private BigDecimal total;

    // Suma acumulada de los pagos registrados hasta el momento para esta orden
    @Schema(description = "Monto total pagado hasta el momento", example = "200.00")
    private BigDecimal totalPagado;

    // Monto restante por cobrar (total - totalPagado; 0.00 cuando esta liquidada o cancelada)
    @Schema(description = "Saldo pendiente por liquidar", example = "206.00")
    private BigDecimal saldoPendiente;

    // Lista de renglones (servicios, insumos clinicos o productos de tienda) de la orden
    @Schema(description = "Desglose de conceptos incluidos en la orden")
    private List<OrdenDetalleResponseDTO> detalles;

    // Lista de pagos registrados para la orden en orden cronologico
    @Schema(description = "Pagos registrados para la orden")
    private List<PagoResponseDTO> pagos;
}
