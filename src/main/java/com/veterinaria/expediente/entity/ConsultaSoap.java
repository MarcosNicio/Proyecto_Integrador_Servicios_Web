package com.veterinaria.expediente.entity;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.personal.entity.Personal;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Entidad que representa la tabla {@code CONSULTAS_SOAP}: la consulta médica de una cita, en formato
 * SOAP (Subjetivo = motivo, Objetivo = constantes vitales, Apreciación = diagnóstico, Plan = observaciones).
 * <p>
 * La base garantiza una sola consulta por cita ({@code id_cita} es único).
 */
@Entity
@Table(name = "CONSULTAS_SOAP")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"cita", "mascota", "veterinario"})
public class ConsultaSoap {

    /** Identificador único (llave primaria autoincremental). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_consulta")
    private Integer idConsulta;

    /** Cita que originó la consulta (una sola consulta por cita). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cita", nullable = false, unique = true)
    private Cita cita;

    /** Mascota atendida. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_mascota", nullable = false)
    private Mascota mascota;

    /** Veterinario que atendió. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_veterinario", nullable = false)
    private Personal veterinario;

    /** Fecha y hora en que se guardó la consulta. */
    @Column(name = "fecha_consulta", nullable = false)
    private LocalDateTime fechaConsulta;

    /** S: motivo de la consulta y lo que refiere el dueño. */
    @Column(name = "motivo_consulta", nullable = false, columnDefinition = "TEXT")
    private String motivoConsulta;

    /** O: peso medido en la consulta (kg). */
    @Column(name = "peso_kg", precision = 5, scale = 2)
    private BigDecimal pesoKg;

    /** O: temperatura corporal (°C). */
    @Column(name = "temperatura_c", precision = 4, scale = 1)
    private BigDecimal temperaturaC;

    /** O: frecuencia cardiaca (latidos por minuto). */
    @Column(name = "frecuencia_cardiaca")
    private Integer frecuenciaCardiaca;

    /** O: frecuencia respiratoria (respiraciones por minuto). */
    @Column(name = "frecuencia_respiratoria")
    private Integer frecuenciaRespiratoria;

    /** A: diagnóstico. */
    @Column(name = "diagnostico", nullable = false, columnDefinition = "TEXT")
    private String diagnostico;

    /** P: plan de tratamiento y observaciones. */
    @Column(name = "observaciones_plan", columnDefinition = "TEXT")
    private String observacionesPlan;

    @PrePersist
    void prePersist() {
        if (fechaConsulta == null) {
            fechaConsulta = LocalDateTime.now();
        }
    }
}
