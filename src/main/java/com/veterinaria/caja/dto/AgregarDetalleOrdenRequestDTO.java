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

// DTO de peticion para agregar un nuevo renglon (servicio, insumo clinico o producto de tienda)
// a una orden de cobro que permanece en estado PENDIENTE_COBRO y sin pagos registrados.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Datos para agregar un renglon adicional a una orden pendiente de cobro")
public class AgregarDetalleOrdenRequestDTO {

    // Clasificacion del renglon a agregar (SERVICIO, INSUMO_CLINICO o PRODUCTO_TIENDA)
    @NotNull(message = "El tipo de item es obligatorio")
    @Schema(
            description = "Tipo de item a agregar (SERVICIO, INSUMO_CLINICO o PRODUCTO_TIENDA)",
            example = "PRODUCTO_TIENDA",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private TipoItemOrden tipoItem;

    // Identificador del servicio del catalogo (obligatorio cuando tipoItem es SERVICIO)
    @Schema(description = "Identificador del servicio (obligatorio si tipoItem es SERVICIO)", example = "2")
    private Integer idServicio;

    // Identificador del producto de inventario (obligatorio cuando tipoItem es INSUMO_CLINICO o PRODUCTO_TIENDA)
    @Schema(description = "Identificador del producto (obligatorio si tipoItem es INSUMO_CLINICO o PRODUCTO_TIENDA)", example = "7")
    private Integer idProducto;

    // Cantidad de unidades del concepto a cobrar (minimo 1)
    @NotNull(message = "La cantidad es obligatoria")
    @Min(value = 1, message = "La cantidad debe ser mayor o igual a 1")
    @Schema(
            description = "Cantidad del concepto a agregar (debe ser mayor o igual a 1)",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private Integer cantidad;
}
