package com.veterinaria.agenda.dto;

import com.veterinaria.agenda.entity.EstadoCita;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// DTO de respuesta con el detalle enriquecido de una cita para el panel diario de recepción,
// agenda del veterinario y consulta de citas del cliente.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Detalle completo de una cita en el flujo de recepción y sala de espera")
public class CitaRecepcionResponseDTO {

    // Identificador único de la cita
    @Schema(description = "Identificador único de la cita", example = "12")
    private Integer idCita;

    // Estado actual de la cita en la máquina de estados
    @Schema(description = "Estado actual de la cita", example = "EN_SALA_ESPERA")
    private EstadoCita estado;

    // Fecha y hora programada de inicio
    @Schema(description = "Fecha y hora de inicio de la cita", example = "2026-11-28T10:00:00")
    private LocalDateTime fechaHoraInicio;

    // Fecha y hora programada de finalización
    @Schema(description = "Fecha y hora de fin de la cita", example = "2026-11-28T10:30:00")
    private LocalDateTime fechaHoraFin;

    // Costo estimado calculado al agendar la cita
    @Schema(description = "Costo estimado de la cita", example = "450.00")
    private BigDecimal costoEstimado;

    // Hora real de llegada del paciente a sala de espera (null si aún no hace check-in)
    @Schema(description = "Fecha y hora real de llegada del paciente al pasar a EN_SALA_ESPERA", example = "2026-11-28T09:52:00")
    private LocalDateTime horaLlegada;

    // Motivo registrado al cancelar la cita (null si no ha sido cancelada)
    @Schema(description = "Motivo de cancelación registrado cuando la cita pasa a CANCELADA", example = "El cliente solicitó cancelar por imprevisto")
    private String motivoCancelacion;

    // Notas u observaciones operativas de recepción y atención
    @Schema(description = "Notas operativas u observaciones registradas en la cita", example = "Paciente nervioso, ingresar directo a consultorio")
    private String notas;

    // Fecha y hora en que se registró la cita en el sistema
    @Schema(description = "Fecha y hora de creación del registro de la cita", example = "2026-11-27T18:15:00")
    private LocalDateTime createdAt;

    // Identificador de la mascota atendida
    @Schema(description = "Identificador de la mascota", example = "5")
    private Integer idMascota;

    // Nombre de la mascota
    @Schema(description = "Nombre de la mascota", example = "Firulais")
    private String nombreMascota;

    // Especie de la mascota
    @Schema(description = "Especie de la mascota", example = "Perro")
    private String especieMascota;

    // Identificador del cliente propietario
    @Schema(description = "Identificador del cliente propietario", example = "3")
    private Integer idCliente;

    // Nombre completo del cliente propietario
    @Schema(description = "Nombre completo del cliente propietario", example = "Ana López García")
    private String nombreCliente;

    // Teléfono de contacto del cliente propietario
    @Schema(description = "Teléfono de contacto del cliente", example = "5551234567")
    private String telefonoCliente;

    // Identificador del servicio agendado
    @Schema(description = "Identificador del servicio agendado", example = "1")
    private Integer idServicio;

    // Nombre del servicio agendado
    @Schema(description = "Nombre del servicio agendado", example = "Consulta General")
    private String nombreServicio;

    // Duración estimada del servicio en minutos
    @Schema(description = "Duración estimada del servicio en minutos", example = "30")
    private Integer duracionMinutos;

    // Identificador del veterinario asignado
    @Schema(description = "Identificador del veterinario asignado (id_personal)", example = "2")
    private Integer idVeterinario;

    // Nombre completo del veterinario asignado
    @Schema(description = "Nombre completo del veterinario asignado", example = "Laura Zamora")
    private String nombreVeterinario;

    // Identificador del consultorio asignado (puede ser null si aún no se asigna)
    @Schema(description = "Identificador del consultorio asignado (null si no tiene asignado)", example = "1")
    private Integer idConsultorio;

    // Nombre del consultorio asignado (puede ser null)
    @Schema(description = "Nombre del consultorio asignado", example = "Consultorio 1")
    private String nombreConsultorio;

    // Nombre del tipo de consultorio asignado (puede ser null)
    @Schema(description = "Nombre del tipo de consultorio asignado", example = "Consulta")
    private String nombreTipoConsultorio;
}
