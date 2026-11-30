package com.veterinaria.expediente.dto;

import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.expediente.entity.TipoAplicacion;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Consulta SOAP guardada, con su receta, los insumos aplicados, el carnet y la orden de cobro generada.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Consulta SOAP guardada")
public class ConsultaSoapResponseDTO {

    @Schema(description = "ID de la consulta", example = "3")
    private Integer idConsulta;
    @Schema(description = "ID de la cita atendida", example = "12")
    private Integer idCita;
    @Schema(description = "Estado en que quedó la cita", example = "COMPLETADA")
    private EstadoCita estadoCita;
    @Schema(description = "ID de la mascota", example = "5")
    private Integer idMascota;
    @Schema(description = "Nombre de la mascota", example = "Firulais")
    private String nombreMascota;
    @Schema(description = "ID del veterinario (id_personal)", example = "2")
    private Integer idVeterinario;
    @Schema(description = "Nombre del veterinario", example = "Laura Zamora")
    private String nombreVeterinario;
    @Schema(description = "Fecha y hora en que se guardó")
    private LocalDateTime fechaConsulta;
    private String motivoConsulta;
    private BigDecimal pesoKg;
    private BigDecimal temperaturaC;
    private Integer frecuenciaCardiaca;
    private Integer frecuenciaRespiratoria;
    private String diagnostico;
    private String observacionesPlan;
    @Schema(description = "Receta emitida, si hubo")
    private RecetaResponse receta;
    @Schema(description = "Insumos descontados del inventario y cobrados")
    private List<InsumoResponse> insumos;
    @Schema(description = "Vacunas o desparasitaciones registradas en el carnet")
    private List<AplicacionResponse> aplicaciones;
    @Schema(description = "ID de la orden de cobro creada en PENDIENTE_COBRO", example = "8")
    private Integer idOrdenCobro;
    @Schema(description = "Total de la orden de cobro con impuestos", example = "464.00")
    private BigDecimal totalOrdenCobro;

    /** Receta emitida. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RecetaResponse {
        private Integer idReceta;
        private String medicamentosDosis;
        private String indicaciones;
        private String archivoPdfUrl;
        private LocalDateTime fechaEmision;
    }

    /** Insumo descontado del inventario. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class InsumoResponse {
        private Integer idProducto;
        private String nombre;
        private Integer cantidad;
    }

    /** Registro del carnet de vacunación. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AplicacionResponse {
        private Integer idCarnet;
        private Integer idConsulta;
        private TipoAplicacion tipo;
        private String nombreBiologico;
        private String lote;
        private Integer idProducto;
        private LocalDate fechaAplicacion;
        private LocalDate fechaProximaDosis;
    }
}
