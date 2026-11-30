package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// DTO de petición para cancelar una cita desde recepción o desde el portal del cliente.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Datos requeridos al cancelar una cita")
public class CancelarCitaRequestDTO {

    // Motivo obligatorio de la cancelación (se almacena en CITAS.motivo_cancelacion)
    @NotBlank(message = "El motivo de cancelación es obligatorio")
    @Size(max = 255, message = "El motivo de cancelación no puede exceder los 255 caracteres")
    @Schema(
            description = "Motivo obligatorio de la cancelación",
            example = "El cliente solicitó cancelar por imprevisto",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private String motivo;
}
