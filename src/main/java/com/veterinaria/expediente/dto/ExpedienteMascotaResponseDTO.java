package com.veterinaria.expediente.dto;

import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.entity.TipoAntecedente;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO.AplicacionResponse;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO.RecetaResponse;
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
 * Historial clínico completo de una mascota: datos, antecedentes, consultas con sus recetas, carnet de
 * vacunación y curva de peso.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Historial clínico completo de una mascota")
public class ExpedienteMascotaResponseDTO {

    private MascotaResumen mascota;
    @Schema(description = "Antecedentes clínicos (alergias, cirugías, enfermedades), del más reciente al más antiguo")
    private List<AntecedenteResumen> antecedentes;
    @Schema(description = "Consultas SOAP, de la más reciente a la más antigua")
    private List<ConsultaHistorial> consultas;
    @Schema(description = "Carnet de vacunación completo, de la aplicación más reciente a la más antigua")
    private List<AplicacionResponse> carnet;
    @Schema(description = "Peso medido en cada consulta, de la más antigua a la más reciente")
    private List<PuntoPeso> curvaPeso;

    /** Datos básicos de la mascota. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class MascotaResumen {
        private Integer idMascota;
        private String nombre;
        private String especie;
        private String raza;
        private SexoMascota sexo;
        private LocalDate fechaNacimiento;
        private BigDecimal pesoActualKg;
        private Boolean esterilizado;
        private Boolean activo;
    }

    /** Antecedente clínico. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AntecedenteResumen {
        private Integer idAntecedente;
        private TipoAntecedente tipo;
        private String descripcion;
        private LocalDate fechaRegistro;
    }

    /** Una consulta del historial, con sus recetas y las aplicaciones del carnet de esa consulta. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ConsultaHistorial {
        private Integer idConsulta;
        private Integer idCita;
        private LocalDateTime fechaConsulta;
        private Integer idVeterinario;
        private String nombreVeterinario;
        private String motivoConsulta;
        private BigDecimal pesoKg;
        private BigDecimal temperaturaC;
        private Integer frecuenciaCardiaca;
        private Integer frecuenciaRespiratoria;
        private String diagnostico;
        private String observacionesPlan;
        private List<RecetaResponse> recetas;
        private List<AplicacionResponse> aplicaciones;
    }

    /** Un punto de la curva de peso. */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PuntoPeso {
        private LocalDateTime fecha;
        private BigDecimal pesoKg;
    }
}
