package com.veterinaria.notificaciones.service;

import com.veterinaria.notificaciones.entity.TipoNotificacion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

// Servicio encargado del envio de correos electronicos para el canal EMAIL.
// Opera de forma tolerante a fallos: si el envio SMTP esta deshabilitado (modo desarrollo/pruebas),
// registra el correo en bitacora como simulado; si esta habilitado y falla el servidor SMTP,
// captura la excepcion y retorna false para auditar la notificacion como FALLIDA sin hacer rollback.
@Service
@Slf4j
public class EmailService {

    // Proveedor opcional del cliente SMTP de Spring Mail (solo se invoca cuando emailEnabled = true)
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    // Bandera configurable en application.properties para activar envio SMTP real o modo simulado
    private final boolean emailEnabled;

    // Direccion remitente configurada para los correos salientes de la clinica
    private final String remitente;

    // Constructor con inyeccion de proveedor SMTP y propiedades de configuracion
    public EmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${app.notificaciones.email.enabled:false}") boolean emailEnabled,
            @Value("${app.notificaciones.email.remitente:no-reply@veterinaria.com}") String remitente) {
        this.mailSenderProvider = mailSenderProvider;
        this.emailEnabled = emailEnabled;
        this.remitente = remitente;
    }

    // Envia un correo electronico al destinatario indicado y retorna true si se entrego o simulo con exito.
    // Nunca propaga excepciones SMTP para proteger las transacciones de agenda y caja.
    public boolean enviarCorreo(String destinatario, TipoNotificacion tipo, String mensaje) {
        if (destinatario == null || destinatario.isBlank() || mensaje == null || mensaje.isBlank()) {
            log.warn("No se puede enviar correo porque el destinatario o el mensaje esta vacio");
            return false;
        }

        String asunto = construirAsunto(tipo);

        if (!emailEnabled) {
            log.info("[EMAIL SIMULADO] Para: {} | Asunto: {} | Mensaje: {}", destinatario, asunto, mensaje);
            return true;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("Envio SMTP habilitado pero no existe un bean JavaMailSender configurado para {}", destinatario);
            return false;
        }

        try {
            SimpleMailMessage correo = new SimpleMailMessage();
            correo.setFrom(remitente);
            correo.setTo(destinatario);
            correo.setSubject(asunto);
            correo.setText(mensaje);
            mailSender.send(correo);
            log.info("Correo enviado exitosamente a {} con asunto '{}'", destinatario, asunto);
            return true;
        } catch (RuntimeException ex) {
            log.error("Error al enviar correo SMTP a {}: {}", destinatario, ex.getMessage());
            return false;
        }
    }

    // Construye el asunto estandar del correo electronico segun el tipo oficial de notificacion.
    public String construirAsunto(TipoNotificacion tipo) {
        if (tipo == null) {
            return "[Clínica Veterinaria] Notificación";
        }
        return switch (tipo) {
            case CONFIRMACION_CITA -> "[Clínica Veterinaria] Cita confirmada";
            case RECORDATORIO_24H -> "[Clínica Veterinaria] Recordatorio de cita (24h)";
            case ALERTA_VACUNA -> "[Clínica Veterinaria] Vacuna próxima a vencer";
            case RECIBO_PAGO -> "[Clínica Veterinaria] Recibo de pago disponible";
        };
    }
}
