package com.veterinaria.caja.entity;

// Clasificacion de cada renglon dentro de una orden de cobro (ORDEN_DETALLES.tipo_item).
// Determina si el renglon referencia un servicio o un producto y controla la politica de descuento de inventario.
public enum TipoItemOrden {
    SERVICIO,        // Servicio veterinario del catalogo (consulta, vacuna, cirugia, estetica); no maneja stock
    INSUMO_CLINICO,  // Medicamento o insumo consumido en consulta SOAP (ya descontado con SALIDA_CONSULTA)
    PRODUCTO_TIENDA  // Articulo de mostrador/tienda agregado en caja (se descuenta con SALIDA_VENTA al liquidar)
}
