package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// DTO de petición para asignar o cambiar el consultorio físico de una cita activa.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Datos requeridos para asignar o cambiar el consultorio de una cita")
public class AsignarConsultorioRequestDTO {

    // Identificador del consultorio físico a asignar (obligatorio y positivo)
    @NotNull(message = "El ID del consultorio es obligatorio")
    @Positive(message = "El ID del consultorio debe ser un número positivo")
    @Schema(description = "Identificador del consultorio físico a asignar", example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer idConsultorio;
}
