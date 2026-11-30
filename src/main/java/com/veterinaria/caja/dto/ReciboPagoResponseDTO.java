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

// DTO de respuesta orientado a comprobante e impresion de recibo para una orden liquidada (PAGADA).
// Reune datos fiscales/contacto del cliente, partidas congeladas, totales y desglose de pagos con sus folios.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Comprobante de pago detallado para consulta del cliente o generacion de recibo PDF")
public class ReciboPagoResponseDTO {

    // Identificador unico de la orden liquidada
    @Schema(description = "Identificador unico de la orden de cobro", example = "4")
    private Integer idOrden;

    // Identificador de la cita clinica asociada (null si fue venta directa de tienda)
    @Schema(description = "Identificador de la cita de origen (null en venta directa)", example = "12")
    private Integer idCita;

    // Estado de la orden (siempre PAGADA al emitirse un recibo oficial)
    @Schema(description = "Estado de la orden", example = "PAGADA")
    private EstadoOrden estado;

    // Fecha y hora en que se emitio la orden
    @Schema(description = "Fecha y hora de emision de la orden", example = "2026-11-29T11:45:00")
    private LocalDateTime fechaEmisionOrden;

    // Fecha y hora del pago final con el que se liquido la orden
    @Schema(description = "Fecha y hora en que se liquido completamente la orden", example = "2026-11-29T12:15:30")
    private LocalDateTime fechaLiquidacion;

    // Identificador del cliente titular del comprobante
    @Schema(description = "Identificador del cliente", example = "3")
    private Integer idCliente;

    // Nombre completo del cliente
    @Schema(description = "Nombre completo del cliente", example = "Ana Lopez Garcia")
    private String nombreCliente;

    // Telefono de contacto del cliente
    @Schema(description = "Telefono de contacto del cliente", example = "5551234567")
    private String telefonoCliente;

    // Direccion registrada del cliente (puede ser null si no se capturo)
    @Schema(description = "Direccion registrada del cliente", example = "Av. Reforma 123, Col. Centro")
    private String direccionCliente;

    // Nombre del veterinario que atendio la consulta (null en venta de tienda)
    @Schema(description = "Nombre del veterinario que atendio la consulta", example = "Laura Zamora")
    private String nombreVeterinario;

    // Nombre del cajero que realizo el cobro (puede ser null si cobro un ADMIN sin perfil en PERSONAL)
    @Schema(description = "Nombre del cajero que proceso el cobro", example = "Carlos Mendez")
    private String nombreCajero;

    // Suma de subtotales de las partidas antes de impuestos
    @Schema(description = "Subtotal antes de impuestos", example = "350.00")
    private BigDecimal subtotal;

    // Impuestos aplicados a la orden
    @Schema(description = "Impuestos aplicados", example = "56.00")
    private BigDecimal impuestos;

    // Monto total de la orden
    @Schema(description = "Total final de la orden", example = "406.00")
    private BigDecimal total;

    // Monto total pagado (coincide con total en una orden liquidada)
    @Schema(description = "Monto total pagado", example = "406.00")
    private BigDecimal totalPagado;

    // Desglose historico congelado de cada servicio, insumo o producto cobrado
    @Schema(description = "Partidas cobradas con su descripcion y precio unitario congelados")
    private List<OrdenDetalleResponseDTO> detalles;

    // Lista de pagos aplicados con su folio de recibo, metodo, monto y referencia
    @Schema(description = "Pagos aplicados con folio unico, metodo de pago y referencia")
    private List<PagoResponseDTO> pagos;
}
