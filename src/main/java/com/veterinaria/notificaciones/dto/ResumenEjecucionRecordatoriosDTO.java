package com.veterinaria.notificaciones.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

// DTO de respuesta que resume el resultado de una ejecucion manual o programada de RecordatorioScheduler.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Resumen de notificaciones generadas y despachadas por las tareas de recordatorios")
public class ResumenEjecucionRecordatoriosDTO {

    // Cantidad de eventos de citas PENDIENTE dentro de las proximas 24 horas que generaron RECORDATORIO_24H
    @Schema(description = "Cantidad de citas que generaron recordatorio de 24 horas", example = "3")
    private int recordatoriosCitasGenerados;

    // Cantidad de dosis proximas o recien vencidas que generaron ALERTA_VACUNA
    @Schema(description = "Cantidad de vacunas/desparasitaciones que generaron alerta", example = "2")
    private int alertasVacunasGeneradas;

    // Cantidad de notificaciones previamente en cola PENDIENTE que fueron procesadas al llegar su fecha
    @Schema(description = "Cantidad de notificaciones programadas en cola que fueron despachadas", example = "1")
    private int notificacionesColaProcesadas;

    // Marca de tiempo exacta en la que se ejecuto el barrido
    @Schema(description = "Fecha y hora en que se ejecuto el proceso", example = "2026-11-30T08:00:00")
    private LocalDateTime fechaEjecucion;
}
