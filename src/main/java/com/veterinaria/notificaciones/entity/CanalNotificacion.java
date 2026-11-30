package com.veterinaria.notificaciones.entity;

// Canales de entrega disponibles para las notificaciones del sistema.
// Corresponden exactamente a la restriccion CHECK de la columna NOTIFICACIONES.canal.
public enum CanalNotificacion {
    EMAIL,    // Envio por correo electronico a traves de EmailService (SMTP o modo simulado)
    PUSH,     // Notificacion push (canal previsto para integraciones moviles/web push)
    WHATSAPP, // Mensajeria por WhatsApp (canal previsto para integracion externa)
    IN_APP    // Notificacion visible en la campana y centro de notificaciones del portal web
}
