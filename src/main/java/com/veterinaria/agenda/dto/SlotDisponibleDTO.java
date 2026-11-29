package com.veterinaria.agenda.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalTime;

/**
 * Un horario libre para agendar una cita: hora de inicio y hora en que terminaría.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Horario libre para agendar la cita")
public class SlotDisponibleDTO {

    @JsonFormat(pattern = "HH:mm")
    @Schema(description = "Hora de inicio de la cita", type = "string", example = "09:30")
    private LocalTime horaInicio;

    @JsonFormat(pattern = "HH:mm")
    @Schema(description = "Hora en que terminaría la cita (inicio + duración del servicio)", type = "string", example = "10:00")
    private LocalTime horaFin;
}
