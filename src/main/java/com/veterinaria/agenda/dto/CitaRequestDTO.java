package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Datos para agendar una cita. El consultorio y el costo no se envían: los asigna y calcula el sistema.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Datos para agendar una cita")
public class CitaRequestDTO {

    @NotNull(message = "La mascota es obligatoria")
    @Schema(description = "ID de la mascota que va a la cita", example = "5")
    private Integer idMascota;

    @NotNull(message = "El servicio es obligatorio")
    @Schema(description = "ID del servicio a agendar", example = "1")
    private Integer idServicio;

    @NotNull(message = "El veterinario es obligatorio")
    @Schema(description = "ID del veterinario (id_personal)", example = "2")
    private Integer idVeterinario;

    @NotNull(message = "La fecha y hora de inicio son obligatorias")
    @Schema(description = "Inicio de la cita; debe ser uno de los horarios libres que devuelve la disponibilidad",
            type = "string", example = "2031-06-09T09:30:00")
    private LocalDateTime fechaHoraInicio;

    @Size(max = 2000, message = "Las notas no pueden exceder los 2000 caracteres")
    @Schema(description = "Notas opcionales de quien agenda", example = "Primera visita, el perro es nervioso")
    private String notas;
}
