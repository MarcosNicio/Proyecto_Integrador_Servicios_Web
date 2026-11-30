package com.veterinaria.caja.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

// DTO de respuesta para el corte y resumen diario de caja desglosado por metodo de pago.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Resumen financiero diario de caja desglosado por metodo de pago y estado de ordenes")
public class ResumenCajaDiariaResponseDTO {

    // Fecha de la jornada consultada para el corte de caja
    @Schema(description = "Fecha consultada en formato ISO", example = "2026-11-29")
    private LocalDate fecha;

    // Total recaudado mediante pagos en efectivo durante la jornada
    @Schema(description = "Total recaudado en EFECTIVO en la fecha", example = "1250.00")
    private BigDecimal efectivo;

    // Total recaudado mediante pagos con tarjeta durante la jornada
    @Schema(description = "Total recaudado con TARJETA en la fecha", example = "2340.50")
    private BigDecimal tarjeta;

    // Total recaudado mediante transferencias electronicas durante la jornada
    @Schema(description = "Total recaudado por TRANSFERENCIA en la fecha", example = "890.00")
    private BigDecimal transferencia;

    // Suma total recaudada considerando todos los metodos de pago en la jornada
    @Schema(description = "Suma total recaudada en la fecha", example = "4480.50")
    private BigDecimal totalRecaudado;

    // Numero total de transacciones de pago registradas en la fecha
    @Schema(description = "Cantidad total de pagos registrados en la fecha", example = "9")
    private long cantidadPagos;

    // Numero de ordenes distintas en estado PAGADA que recibieron pagos en la jornada
    @Schema(description = "Cantidad de ordenes liquidadas (PAGADA) con cobro en la fecha", example = "7")
    private long ordenesLiquidadas;

    // Numero total de ordenes actualmente abiertas en estado PENDIENTE_COBRO en la clinica
    @Schema(description = "Cantidad actual de ordenes en estado PENDIENTE_COBRO", example = "3")
    private long ordenesPendientes;
}
