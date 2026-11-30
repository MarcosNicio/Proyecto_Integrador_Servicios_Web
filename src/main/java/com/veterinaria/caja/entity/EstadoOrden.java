package com.veterinaria.caja.entity;

// Estados posibles en el ciclo de vida de una orden de cobro en caja.
// Corresponden a los valores permitidos por la restriccion CHECK de la columna ORDENES_COBRO.estado.
public enum EstadoOrden {
    PENDIENTE_COBRO, // Orden generada (desde consulta o mostrador) aun pendiente de liquidarse por completo
    PAGADA,          // Orden liquidada al 100% con uno o mas pagos; estado terminal inmutable
    CANCELADA        // Orden anulada sin pagos previos; estado terminal que permite reemitir si provenia de una cita
}
