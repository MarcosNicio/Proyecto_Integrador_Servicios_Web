package com.veterinaria.notificaciones.entity;

import com.veterinaria.auth.entity.Usuario;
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

import java.time.LocalDateTime;

// Entidad JPA que representa la tabla NOTIFICACIONES.
// Modela tanto avisos inmediatos (IN_APP / EMAIL) como recordatorios programados en cola.
// La tabla cuenta con indices idx_notificaciones_usuario e idx_notificaciones_pendientes
// y borrado en cascada cuando se elimina el usuario destinatario.
@Entity
@Table(name = "NOTIFICACIONES")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"usuario"})
public class Notificacion {

    // Identificador unico de la notificacion (llave primaria autoincremental)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_notificacion")
    private Integer idNotificacion;

    // Usuario destinatario autenticable al que pertenece la notificacion
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    // Clasificacion funcional del aviso (CONFIRMACION_CITA, RECORDATORIO_24H, ALERTA_VACUNA o RECIBO_PAGO)
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 30)
    private TipoNotificacion tipo;

    // Canal por el cual se entrega o registra la notificacion (EMAIL, PUSH, WHATSAPP o IN_APP)
    @Enumerated(EnumType.STRING)
    @Column(name = "canal", nullable = false, length = 20)
    private CanalNotificacion canal;

    // Contenido descriptivo del aviso entregado al usuario
    @Column(name = "mensaje", nullable = false, columnDefinition = "TEXT")
    private String mensaje;

    // Estado de entrega de la notificacion (PENDIENTE, ENVIADA o FALLIDA)
    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    @Builder.Default
    private EstadoNotificacion estado = EstadoNotificacion.PENDIENTE;

    // Fecha y hora programada para despacho diferido (opcional; null en envios inmediatos)
    @Column(name = "fecha_programada")
    private LocalDateTime fechaProgramada;

    // Fecha y hora real en la que se completo la entrega (null mientras este PENDIENTE o FALLIDA)
    @Column(name = "fecha_envio")
    private LocalDateTime fechaEnvio;

    // Se ejecuta automaticamente antes de insertar el registro.
    // Inicializa el estado en PENDIENTE si no fue especificado, ya que Hibernate envia todas
    // las columnas en el INSERT y el DEFAULT de PostgreSQL no se aplicaria.
    @PrePersist
    void prePersist() {
        if (estado == null) {
            estado = EstadoNotificacion.PENDIENTE;
        }
    }
}
