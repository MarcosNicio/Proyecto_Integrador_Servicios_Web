package com.veterinaria.expediente.entity;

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

import java.time.LocalDateTime;

/**
 * Entidad que representa la tabla {@code RECETAS_MEDICAS}: la receta digital emitida en una consulta.
 * El archivo PDF se genera en el Sprint 5; por ahora solo se guarda el texto.
 */
@Entity
@Table(name = "RECETAS_MEDICAS")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "consulta")
public class RecetaMedica {

    /** Identificador único (llave primaria autoincremental). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_receta")
    private Integer idReceta;

    /** Consulta en la que se emitió. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_consulta", nullable = false)
    private ConsultaSoap consulta;

    /** Medicamentos con su dosis, en texto libre. */
    @Column(name = "medicamentos_dosis", nullable = false, columnDefinition = "TEXT")
    private String medicamentosDosis;

    /** Indicaciones para el dueño (opcional). */
    @Column(name = "indicaciones", columnDefinition = "TEXT")
    private String indicaciones;

    /** Dirección del PDF generado (Sprint 5); {@code null} mientras no exista. */
    @Column(name = "archivo_pdf_url", length = 255)
    private String archivoPdfUrl;

    /** Fecha y hora de emisión. */
    @Column(name = "fecha_emision", nullable = false)
    private LocalDateTime fechaEmision;

    @PrePersist
    void prePersist() {
        if (fechaEmision == null) {
            fechaEmision = LocalDateTime.now();
        }
    }
}
