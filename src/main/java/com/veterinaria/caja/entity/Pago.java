package com.veterinaria.caja.entity;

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

// Entidad JPA que representa la tabla PAGOS.
// Registra cada abono o pago aplicado a una orden de cobro, permitiendo pagos mixtos
// con distintos metodos de pago y emitiendo un folio de recibo unico por transaccion.
// La base garantiza monto > 0 mediante chk_pago_monto y unicidad sobre folio_recibo.
@Entity
@Table(name = "PAGOS")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "orden")
public class Pago {

    // Identificador unico del registro de pago (llave primaria autoincremental)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pago")
    private Integer idPago;

    // Orden de cobro a la que se aplica este pago
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_orden", nullable = false)
    private OrdenCobro orden;

    // Metodo utilizado para cubrir este pago (EFECTIVO, TARJETA o TRANSFERENCIA)
    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_pago", nullable = false, length = 30)
    private MetodoPago metodoPago;

    // Importe abonado en este pago (debe ser estrictamente mayor a 0)
    @Column(name = "monto", nullable = false, precision = 10, scale = 2)
    private BigDecimal monto;

    // Referencia bancaria opcional (numero de autorizacion de tarjeta o clave de rastreo de transferencia)
    @Column(name = "referencia_pago", length = 100)
    private String referenciaPago;

    // Folio unico del comprobante de pago (ej. REC-YYYYMMDD-<idOrden>-<secuencia>)
    @Column(name = "folio_recibo", nullable = false, unique = true, length = 50)
    private String folioRecibo;

    // URL opcional del recibo en PDF; permanece null hasta que el modulo de documentos PDF lo genere
    @Column(name = "recibo_pdf_url", length = 255)
    private String reciboPdfUrl;

    // Fecha y hora exacta en que se registro el pago; no se modifica despues de insertarse
    @Column(name = "fecha_pago", nullable = false, updatable = false)
    private LocalDateTime fechaPago;

    // Se ejecuta automaticamente antes de insertar el registro.
    // Asigna la fecha y hora actual si no se indico, ya que Hibernate envia todas las columnas en el INSERT.
    @PrePersist
    void prePersist() {
        if (fechaPago == null) {
            fechaPago = LocalDateTime.now();
        }
    }
}
