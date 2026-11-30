package com.veterinaria.caja.entity;

// Metodos de pago aceptados en caja para liquidar parcial o totalmente una orden de cobro.
// Corresponden a los valores permitidos por la restriccion CHECK de la columna PAGOS.metodo_pago.
public enum MetodoPago {
    EFECTIVO,      // Pago en moneda fisica entregado en mostrador
    TARJETA,       // Pago procesado mediante terminal bancaria (debito o credito)
    TRANSFERENCIA  // Pago recibido mediante transferencia electronica o SPEI
}
