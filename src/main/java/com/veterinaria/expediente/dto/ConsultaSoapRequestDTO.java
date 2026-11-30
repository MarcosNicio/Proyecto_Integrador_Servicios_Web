package com.veterinaria.expediente.dto;

import com.veterinaria.expediente.entity.TipoAplicacion;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Datos para guardar la consulta SOAP de una cita. En una sola petición puede incluir la receta, los
 * insumos aplicados (que se descuentan del inventario y se cobran) y las vacunas o desparasitaciones.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Consulta SOAP con receta, insumos aplicados y carnet opcionales")
public class ConsultaSoapRequestDTO {

    @NotNull(message = "La cita es obligatoria")
    @Schema(description = "ID de la cita en estado EN_ATENCION", example = "12")
    private Integer idCita;

    @NotBlank(message = "El motivo de la consulta es obligatorio")
    @Size(max = 5000, message = "El motivo no puede exceder los 5000 caracteres")
    @Schema(description = "S: motivo de la consulta y lo que refiere el dueño", example = "Vómito desde ayer")
    private String motivoConsulta;

    @DecimalMin(value = "0.01", message = "El peso debe ser mayor a 0")
    @Digits(integer = 3, fraction = 2, message = "El peso admite hasta 3 enteros y 2 decimales")
    @Schema(description = "O: peso medido en kg; actualiza el peso de la mascota", example = "12.40")
    private BigDecimal pesoKg;

    @DecimalMin(value = "25.0", message = "La temperatura debe estar entre 25 y 45 °C")
    @DecimalMax(value = "45.0", message = "La temperatura debe estar entre 25 y 45 °C")
    @Digits(integer = 2, fraction = 1, message = "La temperatura admite 2 enteros y 1 decimal")
    @Schema(description = "O: temperatura corporal en °C", example = "38.6")
    private BigDecimal temperaturaC;

    @Min(value = 1, message = "La frecuencia cardiaca debe estar entre 1 y 400")
    @Max(value = 400, message = "La frecuencia cardiaca debe estar entre 1 y 400")
    @Schema(description = "O: latidos por minuto", example = "110")
    private Integer frecuenciaCardiaca;

    @Min(value = 1, message = "La frecuencia respiratoria debe estar entre 1 y 200")
    @Max(value = 200, message = "La frecuencia respiratoria debe estar entre 1 y 200")
    @Schema(description = "O: respiraciones por minuto", example = "28")
    private Integer frecuenciaRespiratoria;

    @NotBlank(message = "El diagnóstico es obligatorio")
    @Size(max = 5000, message = "El diagnóstico no puede exceder los 5000 caracteres")
    @Schema(description = "A: diagnóstico", example = "Gastroenteritis leve")
    private String diagnostico;

    @Size(max = 5000, message = "El plan no puede exceder los 5000 caracteres")
    @Schema(description = "P: plan de tratamiento y observaciones", example = "Dieta blanda 3 días y reposo")
    private String observacionesPlan;

    @Valid
    @Schema(description = "Receta médica opcional")
    private RecetaRequest receta;

    @Valid
    @Schema(description = "Insumos o medicamentos aplicados en la consulta: se descuentan del inventario y se cobran")
    private List<InsumoRequest> insumos;

    @Valid
    @Schema(description = "Vacunas o desparasitaciones aplicadas en la consulta (se guardan en el carnet)")
    private List<AplicacionRequest> aplicaciones;

    /** Receta emitida en la consulta. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Receta médica")
    public static class RecetaRequest {

        @NotBlank(message = "Los medicamentos y su dosis son obligatorios en la receta")
        @Size(max = 5000, message = "Los medicamentos no pueden exceder los 5000 caracteres")
        @Schema(description = "Medicamentos con su dosis", example = "Metronidazol 250 mg, 1 tableta cada 12 h por 5 días")
        private String medicamentosDosis;

        @Size(max = 5000, message = "Las indicaciones no pueden exceder los 5000 caracteres")
        @Schema(description = "Indicaciones para el dueño", example = "Darlo con comida")
        private String indicaciones;
    }

    /** Insumo o medicamento aplicado durante la atención. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Insumo o medicamento aplicado")
    public static class InsumoRequest {

        @NotNull(message = "El producto del insumo es obligatorio")
        @Schema(description = "ID del producto de inventario (medicamento o insumo clínico)", example = "4")
        private Integer idProducto;

        @NotNull(message = "La cantidad del insumo es obligatoria")
        @Min(value = 1, message = "La cantidad debe ser mayor o igual a 1")
        @Schema(description = "Cantidad aplicada", example = "2")
        private Integer cantidad;
    }

    /** Vacuna o desparasitación aplicada. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Vacuna o desparasitación aplicada")
    public static class AplicacionRequest {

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

        @Schema(description = "ID del producto de inventario del que salió (opcional)", example = "7")
        private Integer idProducto;

        @Schema(description = "Fecha de la próxima dosis (debe ser posterior a hoy)", type = "string", example = "2032-06-10")
        private LocalDate fechaProximaDosis;
    }
}
