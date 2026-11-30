package com.veterinaria.caja.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

// DTO de peticion para registrar uno o varios pagos (pago simple, parcial o mixto)
// sobre una orden de cobro en estado PENDIENTE_COBRO.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Solicitud para aplicar uno o varios pagos (pago simple, parcial o mixto) a una orden")
public class CobrarOrdenRequestDTO {

    // Lista no vacia de partidas de pago a registrar en esta operacion de caja
    @NotEmpty(message = "Debe incluir al menos un pago para cobrar la orden")
    @Valid
    @Schema(
            description = "Lista de pagos a aplicar (puede combinar efectivo, tarjeta y transferencia)",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private List<PagoItemRequestDTO> pagos;
}
