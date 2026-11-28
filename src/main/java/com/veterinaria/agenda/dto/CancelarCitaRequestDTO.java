package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// DTO de petición opcional para cancelar una cita desde recepción o desde el portal del cliente.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Datos opcionales al cancelar una cita")
public class CancelarCitaRequestDTO {

    // Motivo opcional de la cancelación (se conserva en las notas de la cita)
    @Size(max = 500, message = "El motivo de cancelación no puede exceder los 500 caracteres")
    @Schema(description = "Motivo opcional de la cancelación", example = "El cliente solicitó cancelar por imprevisto")
    private String motivo;
}
