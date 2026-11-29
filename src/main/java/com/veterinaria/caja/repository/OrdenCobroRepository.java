package com.veterinaria.caja.repository;

import com.veterinaria.caja.entity.EstadoOrden;
import com.veterinaria.caja.entity.OrdenCobro;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

// Repositorio Spring Data JPA para la tabla ORDENES_COBRO.

public interface OrdenCobroRepository extends JpaRepository<OrdenCobro, Integer> {

    // Obtiene el detalle completo de una orden por ID cargando cliente, cita, veterinario, cajero,
    // sus renglones de detalle y los catalogos asociados (servicio y producto) en una sola consulta.
    @EntityGraph(attributePaths = {
            "cliente", "cita", "veterinario", "cajero",
            "detalles", "detalles.servicio", "detalles.producto"
    })
    Optional<OrdenCobro> findDetalleByIdOrden(Integer idOrden);

    // Obtiene una orden aplicando bloqueo pesimista a nivel de fila (SELECT ... FOR UPDATE)
    // para serializar mutaciones concurrentes (agregar/quitar detalle, cobrar o cancelar).
    // No usa @EntityGraph porque PostgreSQL rechaza FOR UPDATE sobre el lado nulo de un OUTER JOIN.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<OrdenCobro> findWithLockByIdOrden(Integer idOrden);

    // Verifica si ya existe una orden para una cita cuyo estado sea distinto al indicado.
    // Permite impedir ordenes duplicadas activas (PENDIENTE_COBRO o PAGADA) y habilitar reemision si la previa fue CANCELADA.
    boolean existsByCitaIdCitaAndEstadoNot(Integer idCita, EstadoOrden estado);

    // Lista ordenes cuya fecha de creacion cae en el rango semiabierto [inicioRango, finRango),
    // ordenadas de la mas reciente a la mas antigua.
    @EntityGraph(attributePaths = {
            "cliente", "cita", "veterinario", "cajero",
            "detalles", "detalles.servicio", "detalles.producto"
    })
    List<OrdenCobro> findByFechaCreacionGreaterThanEqualAndFechaCreacionLessThanOrderByFechaCreacionDescIdOrdenDesc(
            LocalDateTime inicioRango,
            LocalDateTime finRango
    );

    // Lista ordenes filtradas por estado (por ejemplo la bandeja de PENDIENTE_COBRO),
    // ordenadas de la mas reciente a la mas antigua (usa idx_ordenes_estado).
    @EntityGraph(attributePaths = {
            "cliente", "cita", "veterinario", "cajero",
            "detalles", "detalles.servicio", "detalles.producto"
    })
    List<OrdenCobro> findByEstadoOrderByFechaCreacionDescIdOrdenDesc(EstadoOrden estado);

    // Lista el historial completo de ordenes de un cliente especifico,
    // ordenadas de la mas reciente a la mas antigua (usa idx_ordenes_cliente).
    @EntityGraph(attributePaths = {
            "cliente", "cita", "veterinario", "cajero",
            "detalles", "detalles.servicio", "detalles.producto"
    })
    List<OrdenCobro> findByClienteIdClienteOrderByFechaCreacionDescIdOrdenDesc(Integer idCliente);

    // Lista todas las ordenes registradas ordenadas de la mas reciente a la mas antigua.
    @EntityGraph(attributePaths = {
            "cliente", "cita", "veterinario", "cajero",
            "detalles", "detalles.servicio", "detalles.producto"
    })
    List<OrdenCobro> findAllByOrderByFechaCreacionDescIdOrdenDesc();

    // Cuenta la cantidad total de ordenes que se encuentran en un estado especifico (util para el resumen diario).
    long countByEstado(EstadoOrden estado);
}
