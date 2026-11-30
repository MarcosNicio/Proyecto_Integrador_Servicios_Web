package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// DTO de petición para actualizar las notas operativas de una cita activa en recepción.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Datos para actualizar las notas operativas de una cita")
public class ActualizarNotasCitaRequestDTO {

    // Notas u observaciones de recepción (opcional; enviar vacío o null limpia las notas)
    @Size(max = 2000, message = "Las notas no pueden exceder los 2000 caracteres")
    @Schema(description = "Notas operativas u observaciones para recepción y veterinario", example = "Propietario llegó con 10 minutos de anticipación")
    private String notas;
}
