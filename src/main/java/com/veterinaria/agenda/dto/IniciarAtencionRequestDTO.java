package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// DTO de petición opcional para pasar una cita de EN_SALA_ESPERA a EN_ATENCION.
// Permite asignar o confirmar un consultorio en el mismo paso.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Datos opcionales al iniciar la atención de una cita en consultorio")
public class IniciarAtencionRequestDTO {

    // Identificador opcional del consultorio físico donde ingresará el paciente
    @Positive(message = "El ID del consultorio debe ser un número positivo")
    @Schema(description = "Identificador opcional del consultorio a asignar o confirmar al pasar a atención", example = "1")
    private Integer idConsultorio;
}
