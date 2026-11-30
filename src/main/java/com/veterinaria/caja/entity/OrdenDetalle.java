package com.veterinaria.caja.entity;

import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.servicios.entity.Servicio;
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

import java.math.BigDecimal;

// Entidad JPA que representa la tabla ORDEN_DETALLES.
// Almacena cada concepto cobrado dentro de una orden con snapshot inmutable de descripcion y precio unitario
// para proteger la contabilidad historica frente a cambios futuros en los catalogos.
// La base valida chk_detalle_montos (cantidad > 0, precio >= 0, subtotal >= 0) y chk_detalle_item.
@Entity
@Table(name = "ORDEN_DETALLES")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"orden", "servicio", "producto"})
public class OrdenDetalle {

    // Identificador unico del renglon de detalle (llave primaria autoincremental)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle")
    private Integer idDetalle;

    // Orden de cobro a la que pertenece este renglon
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_orden", nullable = false)
    private OrdenCobro orden;

    // Clasificacion del renglon (SERVICIO, INSUMO_CLINICO o PRODUCTO_TIENDA)
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_item", nullable = false, length = 30)
    private TipoItemOrden tipoItem;

    // Servicio del catalogo cuando tipoItem es SERVICIO; debe ser null para insumos o productos de tienda
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_servicio")
    private Servicio servicio;

    // Producto del inventario cuando tipoItem es INSUMO_CLINICO o PRODUCTO_TIENDA; debe ser null para servicios
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_producto")
    private InventarioProducto producto;

    // Nombre o descripcion congelada al momento de agregar el concepto a la orden
    @Column(name = "descripcion_snapshot", nullable = false, length = 150)
    private String descripcionSnapshot;

    // Cantidad cobrada del concepto (debe ser mayor a 0)
    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;

    // Precio unitario congelado al momento de registrar el detalle (mayor o igual a 0)
    @Column(name = "precio_unitario_snapshot", nullable = false, precision = 10, scale = 2)
    private BigDecimal precioUnitarioSnapshot;

    // Importe del renglon calculado como precioUnitarioSnapshot * cantidad a 2 decimales (mayor o igual a 0)
    @Column(name = "subtotal", nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;
}
