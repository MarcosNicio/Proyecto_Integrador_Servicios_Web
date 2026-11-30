package com.veterinaria.agenda.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * Respuesta del motor de disponibilidad: los horarios libres de un veterinario para un servicio
 * en una fecha. Si no hay ninguno, {@code slots} viene vacío y {@code motivoSinHorarios} explica por qué.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Horarios libres de un veterinario para un servicio en una fecha")
public class DisponibilidadResponseDTO {

    @Schema(description = "ID del veterinario consultado", example = "2")
    private Integer veterinarioId;

    @Schema(description = "Nombre completo del veterinario", example = "Ana López")
    private String nombreVeterinario;

    @Schema(description = "ID del servicio a agendar", example = "1")
    private Integer servicioId;

    @Schema(description = "Nombre del servicio", example = "Consulta general")
    private String nombreServicio;

    @Schema(description = "Fecha consultada", example = "2026-12-07")
    private LocalDate fecha;

    @Schema(description = "Duración de la cita en minutos (la del servicio)", example = "30")
    private Integer duracionMinutos;

    @Schema(description = "Horarios libres en orden cronológico; vacío si no hay ninguno")
    private List<SlotDisponibleDTO> slots;

    @Schema(description = "Razón por la que no hay horarios (solo cuando slots viene vacío)",
            example = "La clínica no abre ese día")
    private String motivoSinHorarios;
}
