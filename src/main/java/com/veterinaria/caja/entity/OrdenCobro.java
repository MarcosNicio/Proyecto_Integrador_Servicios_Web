package com.veterinaria.caja.entity;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.personal.entity.Personal;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// Entidad JPA que representa la tabla ORDENES_COBRO.
// Modela la cabecera financiera de una pre-cuenta originada desde una consulta clinica
// o de una venta directa de tienda en mostrador.
// La base garantiza montos no negativos mediante chk_orden_montos (subtotal >= 0, impuestos >= 0, total >= 0).
@Entity
@Table(name = "ORDENES_COBRO")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"cita", "cliente", "veterinario", "cajero", "detalles"})
public class OrdenCobro {

    // Identificador unico de la orden de cobro (llave primaria autoincremental)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orden")
    private Integer idOrden;

    // Cita clinica de origen cuando la orden es una pre-cuenta de consulta; es null en ventas directas de tienda
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cita")
    private Cita cita;

    // Cliente titular responsable del pago de la orden
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cliente", nullable = false)
    private Cliente cliente;

    // Veterinario que atendio la consulta de origen; es null en ventas directas de mostrador
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_veterinario")
    private Personal veterinario;

    // Cajero que creo la venta de tienda o registro el cobro en caja; puede quedar null si cobra un ADMIN sin perfil en PERSONAL
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cajero")
    private Personal cajero;

    // Estado actual dentro de la maquina de estados de caja (PENDIENTE_COBRO, PAGADA o CANCELADA)
    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 30)
    @Builder.Default
    private EstadoOrden estado = EstadoOrden.PENDIENTE_COBRO;

    // Suma de los subtotales de todos los renglones antes de impuestos (mayor o igual a 0)
    @Column(name = "subtotal", nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;

    // Impuestos calculados sobre el subtotal segun la tasa configurada en caja (mayor o igual a 0)
    @Column(name = "impuestos", nullable = false, precision = 10, scale = 2)
    private BigDecimal impuestos;

    // Monto total final a cobrar al cliente (subtotal + impuestos, mayor o igual a 0)
    @Column(name = "total", nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    // Fecha y hora de creacion de la orden; no se modifica despues de insertarse
    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    // Lista de renglones (servicios, insumos clinicos o productos de tienda) incluidos en la orden
    @OneToMany(mappedBy = "orden", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<OrdenDetalle> detalles = new ArrayList<>();

    // Asocia un renglon a la orden manteniendo sincronizada la relacion bidireccional en memoria
    public void agregarDetalle(OrdenDetalle detalle) {
        detalles.add(detalle);
        detalle.setOrden(this);
    }

    // Desvincula un renglon de la orden manteniendo sincronizada la relacion para habilitar orphanRemoval
    public void eliminarDetalle(OrdenDetalle detalle) {
        detalles.remove(detalle);
        detalle.setOrden(null);
    }

    // Se ejecuta automaticamente antes de insertar el registro.
    // Inicializa estado y fechaCreacion porque Hibernate envia todas las columnas en el INSERT
    // y los valores DEFAULT definidos en PostgreSQL no se aplicarian.
    @PrePersist
    void prePersist() {
        if (estado == null) {
            estado = EstadoOrden.PENDIENTE_COBRO;
        }
        if (fechaCreacion == null) {
            fechaCreacion = LocalDateTime.now();
        }
    }
}
