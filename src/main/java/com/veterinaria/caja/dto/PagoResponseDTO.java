package com.veterinaria.caja.dto;

import com.veterinaria.caja.entity.MetodoPago;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// DTO de respuesta que expone un registro individual de pago aplicado a una orden de cobro.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Registro de pago aplicado a una orden de cobro con su folio unico de recibo")
public class PagoResponseDTO {

    // Identificador unico del pago
    @Schema(description = "Identificador unico del pago", example = "8")
    private Integer idPago;

    // Identificador de la orden a la que corresponde el pago
    @Schema(description = "Identificador de la orden de cobro asociada", example = "4")
    private Integer idOrden;

    // Metodo de pago utilizado (EFECTIVO, TARJETA o TRANSFERENCIA)
    @Schema(description = "Metodo de pago utilizado", example = "EFECTIVO")
    private MetodoPago metodoPago;

    // Monto abonado en esta transaccion
    @Schema(description = "Monto cubierto por este pago", example = "406.00")
    private BigDecimal monto;

    // Referencia bancaria opcional registrada en el pago
    @Schema(description = "Referencia bancaria opcional", example = "AUTH-849201")
    private String referenciaPago;

    // Folio unico generado para identificar el comprobante de pago
    @Schema(description = "Folio unico del recibo de pago", example = "REC-20261129-4-1")
    private String folioRecibo;

    // URL del recibo PDF cuando el modulo de documentos PDF lo haya generado (null mientras tanto)
    @Schema(description = "URL del comprobante en PDF (null si aun no se genera)", example = "/api/documentos/recibos/4")
    private String reciboPdfUrl;

    // Fecha y hora exacta en que se registro el pago
    @Schema(description = "Fecha y hora de registro del pago", example = "2026-11-29T12:15:30")
    private LocalDateTime fechaPago;
}
