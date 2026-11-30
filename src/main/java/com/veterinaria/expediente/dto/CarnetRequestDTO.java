package com.veterinaria.expediente.dto;

import com.veterinaria.expediente.entity.TipoAplicacion;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Datos para registrar una vacuna o desparasitación en el carnet, fuera de una consulta o ligada a una ya guardada.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Vacuna o desparasitación para el carnet de una mascota")
public class CarnetRequestDTO {

    @NotNull(message = "La mascota es obligatoria")
    @Schema(description = "ID de la mascota", example = "5")
    private Integer idMascota;

    @NotNull(message = "El tipo de aplicación es obligatorio")
    @Schema(description = "VACUNA o DESPARASITACION", example = "VACUNA")
    private TipoAplicacion tipo;

    @NotBlank(message = "El nombre del biológico es obligatorio")
    @Size(max = 120, message = "El nombre del biológico no puede exceder los 120 caracteres")
    @Schema(description = "Nombre del biológico o desparasitante", example = "Rabia")
    private String nombreBiologico;

    @Size(max = 50, message = "El lote no puede exceder los 50 caracteres")
    @Schema(description = "Lote del producto", example = "L-2031-07")
    private String lote;

    @Schema(description = "Día de la aplicación; si se omite, hoy. No puede ser futuro", type = "string", example = "2031-06-10")
    private LocalDate fechaAplicacion;

    @Schema(description = "Día de la próxima dosis; debe ser posterior a la aplicación", type = "string", example = "2032-06-10")
    private LocalDate fechaProximaDosis;

    @Schema(description = "ID del producto de inventario del que salió (opcional; no descuenta stock)", example = "7")
    private Integer idProducto;

    @Schema(description = "ID de una consulta ya guardada de esa mascota a la que se liga (opcional)", example = "3")
    private Integer idConsulta;
}
