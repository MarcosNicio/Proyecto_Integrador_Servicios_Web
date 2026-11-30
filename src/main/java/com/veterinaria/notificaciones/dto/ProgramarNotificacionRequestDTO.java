package com.veterinaria.notificaciones.dto;

import com.veterinaria.notificaciones.entity.CanalNotificacion;
import com.veterinaria.notificaciones.entity.TipoNotificacion;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

// DTO de peticion administrativa para emitir o programar una notificacion dirigida a un usuario.
// Si fechaProgramada es null o anterior/igual al momento actual, la notificacion se despacha de inmediato;
// si es futura, queda registrada en cola con estado PENDIENTE hasta que la procese RecordatorioScheduler.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Solicitud para emitir de inmediato o programar en cola una notificacion")
public class ProgramarNotificacionRequestDTO {

    // Identificador del usuario destinatario en la tabla USUARIOS
    @NotNull(message = "El identificador del usuario destinatario es obligatorio")
    @Schema(
            description = "Identificador del usuario destinatario",
            example = "4",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private Integer idUsuario;

    // Tipo oficial de notificacion permitido por la tabla NOTIFICACIONES
    @NotNull(message = "El tipo de notificacion es obligatorio")
    @Schema(
            description = "Tipo oficial de notificacion",
            example = "ALERTA_VACUNA",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private TipoNotificacion tipo;

    // Canal por el cual se entregara la notificacion (IN_APP, EMAIL, PUSH o WHATSAPP)
    @NotNull(message = "El canal de notificacion es obligatorio")
    @Schema(
            description = "Canal de entrega de la notificacion",
            example = "IN_APP",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private CanalNotificacion canal;

    // Cuerpo del mensaje a entregar al destinatario
    @NotBlank(message = "El mensaje de la notificacion es obligatorio")
    @Size(max = 2000, message = "El mensaje no puede exceder los 2000 caracteres")
    @Schema(
            description = "Texto descriptivo de la notificacion",
            example = "Recordatorio: Luna tiene programado su refuerzo de vacuna antirrabica esta semana.",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private String mensaje;

    // Fecha y hora futura opcional para encolar la notificacion en estado PENDIENTE
    @Schema(
            description = "Fecha y hora programada para envio diferido (omitir para envio inmediato)",
            example = "2026-12-05T09:00:00"
    )
    private LocalDateTime fechaProgramada;
}
