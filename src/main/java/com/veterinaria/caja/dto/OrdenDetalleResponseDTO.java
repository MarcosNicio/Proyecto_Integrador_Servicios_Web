package com.veterinaria.caja.dto;

import com.veterinaria.caja.entity.TipoItemOrden;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

// DTO de respuesta que expone un renglon congelado dentro de una orden de cobro o recibo.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Detalle de un renglon cobrado con su descripcion y precio unitario congelados")
public class OrdenDetalleResponseDTO {

    // Identificador unico del renglon de detalle
    @Schema(description = "Identificador unico del detalle", example = "15")
    private Integer idDetalle;

    // Clasificacion del renglon (SERVICIO, INSUMO_CLINICO o PRODUCTO_TIENDA)
    @Schema(description = "Tipo de item del renglon", example = "SERVICIO")
    private TipoItemOrden tipoItem;

    // Identificador del servicio del catalogo (null si el renglon corresponde a un producto)
    @Schema(description = "Identificador del servicio (null si es producto)", example = "1")
    private Integer idServicio;

    // Identificador del producto de inventario (null si el renglon corresponde a un servicio)
    @Schema(description = "Identificador del producto (null si es servicio)", example = "7")
    private Integer idProducto;

    // Descripcion historica congelada al momento de agregar el concepto a la orden
    @Schema(description = "Descripcion congelada del concepto cobrado", example = "Consulta General")
    private String descripcionSnapshot;

    // Cantidad de unidades cobradas
    @Schema(description = "Cantidad cobrada", example = "1")
    private Integer cantidad;

    // Precio unitario historico congelado al momento de registrar el detalle
    @Schema(description = "Precio unitario congelado del concepto", example = "350.00")
    private BigDecimal precioUnitarioSnapshot;

    // Importe total del renglon (precioUnitarioSnapshot * cantidad)
    @Schema(description = "Subtotal del renglon", example = "350.00")
    private BigDecimal subtotal;
}
