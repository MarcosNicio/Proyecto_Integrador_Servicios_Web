package com.veterinaria.caja.repository;

import com.veterinaria.caja.entity.OrdenDetalle;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

// Repositorio Spring Data JPA para la tabla ORDEN_DETALLES.
// Aprovecha el indice idx_detalles_orden para consultar y validar pertenencia de renglones por orden.
public interface OrdenDetalleRepository extends JpaRepository<OrdenDetalle, Integer> {

    // Lista los renglones de una orden en el orden en que fueron agregados, cargando servicio y producto sin N+1.
    @EntityGraph(attributePaths = {"servicio", "producto"})
    List<OrdenDetalle> findByOrdenIdOrdenOrderByIdDetalleAsc(Integer idOrden);

    // Busca un renglon especifico verificando simultaneamente que pertenezca a la orden indicada.
    Optional<OrdenDetalle> findByIdDetalleAndOrdenIdOrden(Integer idDetalle, Integer idOrden);

    // Cuenta cuantos renglones tiene actualmente una orden (util para impedir dejar una orden vacia).
    long countByOrdenIdOrden(Integer idOrden);
}
