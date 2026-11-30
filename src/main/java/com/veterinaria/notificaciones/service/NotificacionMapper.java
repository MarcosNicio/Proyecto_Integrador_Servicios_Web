package com.veterinaria.notificaciones.service;

import com.veterinaria.notificaciones.dto.NotificacionResponseDTO;
import com.veterinaria.notificaciones.entity.Notificacion;
import com.veterinaria.notificaciones.entity.TipoNotificacion;
import org.springframework.stereotype.Component;

// Componente auxiliar encargado de transformar entidades Notificacion a NotificacionResponseDTO.
// Resuelve en el backend los campos titulo, categoria y destino a partir de TipoNotificacion
// sin requerir columnas adicionales en la tabla NOTIFICACIONES.
@Component
public class NotificacionMapper {

    // Constantes de categoria utilizadas para agrupar pestanas en el centro de notificaciones
    public static final String CATEGORIA_CITAS = "CITAS";
    public static final String CATEGORIA_VACUNAS = "VACUNAS";
    public static final String CATEGORIA_PAGOS = "PAGOS";

    // Convierte una entidad Notificacion en su DTO enriquecido listo para el Frontend del cliente
    public NotificacionResponseDTO mapearADTO(Notificacion notificacion) {
        TipoNotificacion tipo = notificacion.getTipo();

        return NotificacionResponseDTO.builder()
                .idNotificacion(notificacion.getIdNotificacion())
                .idUsuario(notificacion.getUsuario() != null ? notificacion.getUsuario().getIdUsuario() : null)
                .correoUsuario(notificacion.getUsuario() != null ? notificacion.getUsuario().getCorreo() : null)
                .tipo(tipo)
                .canal(notificacion.getCanal())
                .titulo(resolverTitulo(tipo))
                .categoria(resolverCategoria(tipo))
                .destino(resolverDestino(tipo))
                .mensaje(notificacion.getMensaje())
                .estado(notificacion.getEstado())
                .fechaProgramada(notificacion.getFechaProgramada())
                .fechaEnvio(notificacion.getFechaEnvio())
                .build();
    }

    // Determina el titulo legible que se muestra en la tarjeta y en la campana del portal
    public String resolverTitulo(TipoNotificacion tipo) {
        if (tipo == null) {
            return "Notificación";
        }
        return switch (tipo) {
            case CONFIRMACION_CITA -> "Cita confirmada";
            case RECORDATORIO_24H -> "Recordatorio de cita";
            case ALERTA_VACUNA -> "Vacuna próxima a vencer";
            case RECIBO_PAGO -> "Recibo de pago disponible";
        };
    }

    // Agrupa los cuatro tipos oficiales en categorias de filtro (CITAS agrupa confirmacion y recordatorio 24h)
    public String resolverCategoria(TipoNotificacion tipo) {
        if (tipo == null) {
            return null;
        }
        return switch (tipo) {
            case CONFIRMACION_CITA, RECORDATORIO_24H -> CATEGORIA_CITAS;
            case ALERTA_VACUNA -> CATEGORIA_VACUNAS;
            case RECIBO_PAGO -> CATEGORIA_PAGOS;
        };
    }

    // Resuelve la ruta SPA de navegacion correspondiente al tipo de notificacion
    public String resolverDestino(TipoNotificacion tipo) {
        if (tipo == null) {
            return "/cliente/inicio";
        }
        return switch (tipo) {
            case CONFIRMACION_CITA, RECORDATORIO_24H -> "/cliente/citas";
            case ALERTA_VACUNA -> "/cliente/recetas-y-carnet";
            case RECIBO_PAGO -> "/cliente/pagos";
        };
    }
}
