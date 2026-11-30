package com.veterinaria.expediente.entity;

import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.inventario.entity.InventarioProducto;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDate;

/**
 * Entidad que representa la tabla {@code CARNET_VACUNACION}: una vacuna o desparasitación aplicada a
 * una mascota, con su lote y la fecha de la próxima dosis. Puede registrarse dentro de una consulta o suelta.
 */
@Entity
@Table(name = "CARNET_VACUNACION")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"mascota", "consulta", "producto"})
public class CarnetVacunacion {

    /** Identificador único (llave primaria autoincremental). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_carnet")
    private Integer idCarnet;

    /** Mascota a la que se aplicó. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_mascota", nullable = false)
    private Mascota mascota;

    /** Consulta en la que se aplicó (opcional: puede registrarse suelta). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_consulta")
    private ConsultaSoap consulta;

    /** Producto del inventario del que salió (opcional). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_producto")
    private InventarioProducto producto;

    /** Vacuna o desparasitación. */
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 30)
    private TipoAplicacion tipo;

    /** Nombre del biológico o desparasitante (ej. "Rabia"). */
    @Column(name = "nombre_biologico", nullable = false, length = 120)
    private String nombreBiologico;

    /** Lote del producto (opcional). */
    @Column(name = "lote", length = 50)
    private String lote;

    /** Día en que se aplicó. */
    @Column(name = "fecha_aplicacion", nullable = false)
    private LocalDate fechaAplicacion;

    /** Día de la próxima dosis (opcional). */
    @Column(name = "fecha_proxima_dosis")
    private LocalDate fechaProximaDosis;
}
