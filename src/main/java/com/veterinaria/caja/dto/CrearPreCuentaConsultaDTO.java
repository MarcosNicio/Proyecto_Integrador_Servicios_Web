package com.veterinaria.caja.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

// DTO de contrato del Puente con Caja para generar una pre-cuenta en PENDIENTE_COBRO
// a partir de una cita atendida (invocado desde ExpedienteService o via endpoint auxiliar).
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Solicitud para crear una pre-cuenta de cobro a partir de una cita atendida")
public class CrearPreCuentaConsultaDTO {

    // Identificador de la cita atendida de la cual se obtiene cliente, mascota y veterinario
    @NotNull(message = "El identificador de la cita es obligatorio")
    @Schema(
            description = "Identificador de la cita en estado EN_ATENCION o COMPLETADA",
            example = "12",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private Integer idCita;

    // Lista no vacia de servicios e insumos clinicos efectivamente aplicados durante la consulta
    @NotEmpty(message = "La pre-cuenta debe contener al menos un item")
    @Valid
    @Schema(
            description = "Lista de servicios e insumos clinicos realizados durante la consulta",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private List<ItemPreCuentaDTO> items;
}
