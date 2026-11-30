package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Datos para mover una cita a otro horario y, si se quiere, a otro veterinario.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Nuevo horario (y opcionalmente nuevo veterinario) de una cita")
public class ReagendarCitaRequestDTO {

    @NotNull(message = "La nueva fecha y hora de inicio son obligatorias")
    @Schema(description = "Nuevo inicio de la cita; debe ser un horario libre del veterinario",
            type = "string", example = "2031-06-09T10:30:00")
    private LocalDateTime fechaHoraInicio;

    @Schema(description = "Nuevo veterinario (id_personal). Si se omite, sigue con el mismo", example = "3")
    private Integer idVeterinario;
}
