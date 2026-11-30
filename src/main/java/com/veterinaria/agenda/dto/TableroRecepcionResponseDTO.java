package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

// DTO de respuesta del tablero diario de recepción: combina la fecha consultada,
// el resumen de contadores por estado y la lista cronológica de citas del día.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Tablero diario de recepción con resumen de estados y listado ordenado de citas")
public class TableroRecepcionResponseDTO {

    // Fecha de la jornada consultada
    @Schema(description = "Fecha del tablero consultado", example = "2026-11-28")
    private LocalDate fecha;

    // Contadores de citas por estado para las tarjetas del panel
    @Schema(description = "Contadores resumidos por estado de cita")
    private ResumenEstadosRecepcionDTO resumen;

    // Lista de citas de la jornada ordenadas cronológicamente por fechaHoraInicio
    @Schema(description = "Listado cronológico de citas del día")
    private List<CitaRecepcionResponseDTO> citas;
}
