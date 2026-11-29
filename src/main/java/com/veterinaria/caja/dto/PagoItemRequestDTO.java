package com.veterinaria.caja.dto;

import com.veterinaria.caja.entity.MetodoPago;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

// DTO que representa una partida de pago individual dentro de una operacion de cobro en caja.
// Permite combinar multiples metodos de pago (pago mixto) en una misma solicitud.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Partida individual de pago con su metodo, monto y referencia bancaria opcional")
public class PagoItemRequestDTO {

    // Metodo utilizado para cubrir este abono o pago (EFECTIVO, TARJETA o TRANSFERENCIA)
    @NotNull(message = "El metodo de pago es obligatorio")
    @Schema(
            description = "Metodo de pago utilizado",
            example = "TARJETA",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private MetodoPago metodoPago;

    // Importe abonado en esta partida (debe ser mayor o igual a 0.01 con maximo 2 decimales)
    @NotNull(message = "El monto del pago es obligatorio")
    @DecimalMin(value = "0.01", message = "El monto del pago debe ser mayor a 0")
    @Digits(integer = 8, fraction = 2, message = "El monto debe tener hasta 8 digitos enteros y 2 decimales")
    @Schema(
            description = "Monto a abonar con este metodo de pago (mayor a 0)",
            example = "250.00",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private BigDecimal monto;

    // Referencia bancaria opcional (folio de autorizacion de terminal o clave de rastreo SPEI)
    @Size(max = 100, message = "La referencia de pago no puede exceder los 100 caracteres")
    @Schema(
            description = "Referencia bancaria opcional (autorizacion de tarjeta o rastreo de transferencia)",
            example = "AUTH-849201"
    )
    private String referenciaPago;
}
