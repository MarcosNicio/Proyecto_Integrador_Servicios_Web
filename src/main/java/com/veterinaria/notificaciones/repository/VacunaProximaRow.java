package com.veterinaria.notificaciones.repository;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;

// Proyeccion de solo lectura con los datos minimos de la ultima aplicacion de vacuna o desparasitacion
// cuya fecha_proxima_dosis entra en ventana de alerta para el modulo de notificaciones.
@Getter
@AllArgsConstructor
@Builder
public class VacunaProximaRow {

    // Identificador del registro mas reciente en CARNET_VACUNACION
    private Integer idCarnet;

    // Identificador del usuario propietario destinatario de la alerta
    private Integer idUsuario;

    // Correo electronico del usuario propietario (para el canal EMAIL)
    private String correoUsuario;

    // Identificador de la mascota activa a la que corresponde la dosis
    private Integer idMascota;

    // Nombre de la mascota para redactar un aviso claro en el portal y correo
    private String nombreMascota;

    // Tipo de aplicacion registrada en CARNET_VACUNACION (VACUNA o DESPARASITACION)
    private String tipo;

    // Nombre del biologico o desparasitante aplicado (ej. Rabia, Quintuple)
    private String nombreBiologico;

    // Fecha en la que se aplico esta ultima dosis
    private LocalDate fechaAplicacion;

    // Fecha programada para el siguiente refuerzo que dispara la alerta
    private LocalDate fechaProximaDosis;
}
