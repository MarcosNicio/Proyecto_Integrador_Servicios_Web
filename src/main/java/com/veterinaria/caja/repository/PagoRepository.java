package com.veterinaria.caja.repository;

import com.veterinaria.caja.entity.Pago;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

// Repositorio Spring Data JPA para la tabla PAGOS.
// Aprovecha el indice idx_pagos_orden y la restriccion UNIQUE sobre folio_recibo
// para soportar pagos mixtos, emision de recibos y corte diario de caja.
public interface PagoRepository extends JpaRepository<Pago, Integer> {

    // Lista todos los pagos aplicados a una orden en orden cronologico ascendente.
    List<Pago> findByOrdenIdOrdenOrderByFechaPagoAscIdPagoAsc(Integer idOrden);

    // Lista todos los pagos pertenecientes a un conjunto de ordenes en una sola consulta para evitar N+1 en listados.
    List<Pago> findByOrdenIdOrdenInOrderByFechaPagoAscIdPagoAsc(Collection<Integer> idOrdenes);

    // Verifica si una orden ya cuenta con al menos un pago registrado (bloquea edicion de detalles y cancelacion).
    boolean existsByOrdenIdOrden(Integer idOrden);

    // Cuenta cuantos pagos existen para una orden (permite calcular el numero consecutivo del folio de recibo).
    long countByOrdenIdOrden(Integer idOrden);

    // Busca un pago por su folio de recibo unico cargando la orden y el cliente en una sola consulta.
    @EntityGraph(attributePaths = {"orden", "orden.cliente"})
    Optional<Pago> findByFolioRecibo(String folioRecibo);

    // Lista todos los pagos registrados dentro del rango semiabierto [inicioRango, finRango) para el resumen/corte diario,
    // cargando orden y cliente en la misma consulta para evitar N+1.
    @EntityGraph(attributePaths = {"orden", "orden.cliente"})
    List<Pago> findByFechaPagoGreaterThanEqualAndFechaPagoLessThanOrderByFechaPagoAscIdPagoAsc(
            LocalDateTime inicioRango,
            LocalDateTime finRango
    );
}
