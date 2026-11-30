package com.veterinaria.notificaciones.entity;

// Tipos oficiales de notificacion soportados por el sistema.
// Corresponden exactamente a la restriccion CHECK de la columna NOTIFICACIONES.tipo.
public enum TipoNotificacion {
    CONFIRMACION_CITA, // Aviso inmediato al agendar o reagendar una cita
    RECORDATORIO_24H,  // Recordatorio automatico 24 horas antes de una cita PENDIENTE
    ALERTA_VACUNA,     // Alerta de vacuna o desparasitacion proxima a vencer o recien vencida
    RECIBO_PAGO        // Comprobante automatico cuando una orden de cobro pasa a PAGADA
}
