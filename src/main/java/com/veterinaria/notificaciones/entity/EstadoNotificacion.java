package com.veterinaria.notificaciones.entity;

// Estados del ciclo de vida de una notificacion en la tabla NOTIFICACIONES.
// Corresponden exactamente a la restriccion CHECK de la columna NOTIFICACIONES.estado.
public enum EstadoNotificacion {
    PENDIENTE, // Registrada en cola y pendiente de procesarse/enviarse en su fecha programada
    ENVIADA,   // Entregada correctamente al canal destino (visible en portal si canal = IN_APP)
    FALLIDA    // El intento de entrega fallo (ej. error de servidor SMTP); conservada para auditoria
}
