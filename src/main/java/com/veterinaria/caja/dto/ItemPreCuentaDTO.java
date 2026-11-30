package com.veterinaria.caja.dto;

import com.veterinaria.caja.entity.TipoItemOrden;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// DTO que representa un concepto clinico (servicio o insumo) enviado desde expediente
// para integrar una pre-cuenta de cobro mediante el Puente con Caja.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Concepto individual (servicio o insumo clinico) para generar una pre-cuenta desde consulta")
public class ItemPreCuentaDTO {

    // Tipo de renglon a cobrar en la pre-cuenta (SERVICIO o INSUMO_CLINICO)
    @NotNull(message = "El tipo de item es obligatorio")
    @Schema(
            description = "Tipo de item permitido en una pre-cuenta de consulta (SERVICIO o INSUMO_CLINICO)",
            example = "SERVICIO",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private TipoItemOrden tipoItem;

    // Identificador del servicio del catalogo (obligatorio cuando tipoItem es SERVICIO)
    @Schema(description = "Identificador del servicio veterinario (obligatorio si tipoItem es SERVICIO)", example = "1")
    private Integer idServicio;

    // Identificador del producto del inventario (obligatorio cuando tipoItem es INSUMO_CLINICO)
    @Schema(description = "Identificador del producto de inventario (obligatorio si tipoItem es INSUMO_CLINICO)", example = "4")
    private Integer idProducto;

    // Cantidad aplicada del servicio o insumo clinico (minimo 1)
    @NotNull(message = "La cantidad es obligatoria")
    @Min(value = 1, message = "La cantidad debe ser mayor o igual a 1")
    @Schema(
            description = "Cantidad aplicada del concepto (debe ser mayor o igual a 1)",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private Integer cantidad;
}
