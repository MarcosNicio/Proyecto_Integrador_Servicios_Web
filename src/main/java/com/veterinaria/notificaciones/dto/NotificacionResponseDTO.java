package com.veterinaria.notificaciones.dto;

import com.veterinaria.notificaciones.entity.CanalNotificacion;
import com.veterinaria.notificaciones.entity.EstadoNotificacion;
import com.veterinaria.notificaciones.entity.TipoNotificacion;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

// DTO de respuesta para una notificacion del sistema.
// Enriquece los campos persistidos en NOTIFICACIONES con titulo, categoria y destino
// calculados en el backend para que el Frontend del cliente pueda pintar y navegar directamente.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Notificacion del sistema enriquecida con titulo, categoria de filtro y ruta destino")
public class NotificacionResponseDTO {

    // Identificador unico de la notificacion
    @Schema(description = "Identificador unico de la notificacion", example = "15")
    private Integer idNotificacion;

    // Identificador del usuario destinatario
    @Schema(description = "Identificador del usuario destinatario", example = "4")
    private Integer idUsuario;

    // Correo electronico del usuario destinatario
    @Schema(description = "Correo electronico del usuario destinatario", example = "cliente@correo.com")
    private String correoUsuario;

    // Tipo oficial de la notificacion (CONFIRMACION_CITA, RECORDATORIO_24H, ALERTA_VACUNA o RECIBO_PAGO)
    @Schema(description = "Tipo funcional de notificacion", example = "CONFIRMACION_CITA")
    private TipoNotificacion tipo;

    // Canal por el que se registro o entrego el aviso (IN_APP, EMAIL, PUSH o WHATSAPP)
    @Schema(description = "Canal de entrega de la notificacion", example = "IN_APP")
    private CanalNotificacion canal;

    // Titulo legible resuelto en el backend a partir del tipo de notificacion
    @Schema(description = "Titulo legible listo para mostrar en tarjeta o popover", example = "Cita confirmada")
    private String titulo;

    // Categoria de agrupacion para pestanas del centro de notificaciones (CITAS, VACUNAS o PAGOS)
    @Schema(description = "Categoria de filtro para el portal (CITAS, VACUNAS o PAGOS)", example = "CITAS")
    private String categoria;

    // Ruta SPA destino a la que redirige la notificacion al hacer clic en el portal del cliente
    @Schema(description = "Ruta SPA destino para navegar desde la notificacion", example = "/cliente/citas")
    private String destino;

    // Contenido descriptivo completo del aviso
    @Schema(
            description = "Mensaje descriptivo de la notificacion",
            example = "[CIT-0012 | 2026-12-01 10:00] Tu cita para Luna (Consulta General) ha sido confirmada."
    )
    private String mensaje;

    // Estado de entrega actual de la notificacion (PENDIENTE, ENVIADA o FALLIDA)
    @Schema(description = "Estado de entrega de la notificacion", example = "ENVIADA")
    private EstadoNotificacion estado;

    // Fecha y hora programada para envios diferidos; puede ser null en avisos inmediatos
    @Schema(description = "Fecha y hora programada de envio diferido (opcional)", example = "2026-12-01T08:00:00")
    private LocalDateTime fechaProgramada;

    // Fecha y hora real en la que la notificacion fue entregada; null si sigue PENDIENTE o FALLIDA
    @Schema(description = "Fecha y hora efectiva de envio", example = "2026-11-30T10:15:00")
    private LocalDateTime fechaEnvio;
}
