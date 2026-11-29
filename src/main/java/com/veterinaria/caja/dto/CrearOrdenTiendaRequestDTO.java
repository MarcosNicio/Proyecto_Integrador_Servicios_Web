package com.veterinaria.caja.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

// DTO de peticion para crear una orden de venta directa de tienda en mostrador (sin cita asociada).
// Todos los renglones registrados mediante esta solicitud corresponden al tipo PRODUCTO_TIENDA.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Solicitud para crear una orden de venta directa de productos de tienda en mostrador")
public class CrearOrdenTiendaRequestDTO {

    // Identificador del cliente que realiza la compra en mostrador
    @NotNull(message = "El identificador del cliente es obligatorio")
    @Schema(
            description = "Identificador del cliente titular de la venta",
            example = "3",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private Integer idCliente;

    // Lista no vacia de productos de tienda incluidos en la venta directa
    @NotEmpty(message = "La orden de tienda debe incluir al menos un producto")
    @Valid
    @Schema(
            description = "Productos de tienda a agregar en la orden",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private List<ItemTiendaDTO> items;

    // DTO interno que representa cada producto de tienda y su cantidad dentro de la venta directa
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @Schema(description = "Producto de tienda y cantidad solicitada en mostrador")
    public static class ItemTiendaDTO {

        // Identificador del producto de inventario vendible en tienda
        @NotNull(message = "El identificador del producto es obligatorio")
        @Schema(
                description = "Identificador del producto de inventario (tipo TIENDA)",
                example = "7",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        private Integer idProducto;

        // Cantidad solicitada del producto (minimo 1)
        @NotNull(message = "La cantidad es obligatoria")
        @Min(value = 1, message = "La cantidad debe ser mayor o igual a 1")
        @Schema(
                description = "Cantidad de unidades a vender (debe ser mayor o igual a 1)",
                example = "2",
                requiredMode = Schema.RequiredMode.REQUIRED
        )
        private Integer cantidad;
    }
}
