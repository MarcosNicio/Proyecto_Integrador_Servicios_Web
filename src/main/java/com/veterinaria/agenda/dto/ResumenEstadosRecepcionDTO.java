package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// DTO de respuesta con el conteo de citas agrupadas por estado para el tablero diario de recepción.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Resumen de contadores por estado en el tablero diario de recepción")
public class ResumenEstadosRecepcionDTO {

    // Número total de citas del día consultado
    @Schema(description = "Total de citas en la jornada", example = "14")
    private long total;

    // Citas pendientes de llegada del cliente
    @Schema(description = "Citas en estado PENDIENTE", example = "5")
    private long pendientes;

    // Citas con paciente esperando en sala
    @Schema(description = "Citas en estado EN_SALA_ESPERA", example = "3")
    private long enSalaEspera;

    // Citas actualmente en consulta dentro de un consultorio
    @Schema(description = "Citas en estado EN_ATENCION", example = "2")
    private long enAtencion;

    // Citas cuya atención clínica ya fue completada
    @Schema(description = "Citas en estado COMPLETADA", example = "3")
    private long completadas;

    // Citas canceladas en la jornada
    @Schema(description = "Citas en estado CANCELADA", example = "1")
    private long canceladas;

    // Citas en las que el cliente no se presentó
    @Schema(description = "Citas en estado NO_SHOW", example = "1")
    private long noShow;
}
