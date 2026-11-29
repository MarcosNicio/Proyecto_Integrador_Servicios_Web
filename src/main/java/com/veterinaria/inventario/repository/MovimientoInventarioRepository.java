package com.veterinaria.inventario.repository;

import com.veterinaria.inventario.entity.MovimientoInventario;
import com.veterinaria.inventario.entity.TipoMovimiento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

// Repositorio Spring Data JPA para la bitacora de movimientos de inventario (MOVIMIENTOS_INVENTARIO).
// Aprovecha el indice idx_movimientos_producto (id_producto, fecha_movimiento).
public interface MovimientoInventarioRepository extends JpaRepository<MovimientoInventario, Integer> {

    // Limites fijos de fecha para consultas del Kardex cuando desde o hasta llegan nulos.
    // Evitan predicados (:desde IS NULL OR ...) porque PostgreSQL no infiere el tipo de un timestamp null.
    LocalDateTime FECHA_MINIMA_KARDEX = LocalDateTime.of(1900, 1, 1, 0, 0);
    LocalDateTime FECHA_MAXIMA_KARDEX = LocalDateTime.of(9999, 12, 31, 23, 59, 59);

    // Consulta el historial de movimientos de un producto ordenado del mas reciente al mas antiguo
    List<MovimientoInventario> findByProductoIdProductoOrderByFechaMovimientoDescIdMovimientoDesc(Integer idProducto);

    // Cuenta el total de movimientos registrados para un producto especifico
    long countByProductoIdProducto(Integer idProducto);

    // Consulta el Kardex general o filtrado por producto, tipo de movimiento y rango de fechas opcionales.
    // Reemplaza desde/hasta nulos por limites fijos para garantizar compatibilidad con PostgreSQL.
    default List<MovimientoInventario> buscarKardex(
            Integer idProducto,
            TipoMovimiento tipoMovimiento,
            LocalDateTime desde,
            LocalDateTime hasta
    ) {
        LocalDateTime desdeEfectivo = desde != null ? desde : FECHA_MINIMA_KARDEX;
        LocalDateTime hastaEfectivo = hasta != null ? hasta : FECHA_MAXIMA_KARDEX;
        return buscarKardexEnRango(idProducto, tipoMovimiento, desdeEfectivo, hastaEfectivo);
    }

    // Consulta JPQL del Kardex con limites de fecha siempre no nulos (desde y hasta obligatorios).
    // Carga producto y usuario en la misma consulta para evitar consultas N+1 al armar los DTOs.
    @Query("""
            SELECT m FROM MovimientoInventario m
            JOIN FETCH m.producto p
            JOIN FETCH m.usuario u
            WHERE (:idProducto IS NULL OR p.idProducto = :idProducto)
              AND (:tipoMovimiento IS NULL OR m.tipoMovimiento = :tipoMovimiento)
              AND m.fechaMovimiento >= :desde
              AND m.fechaMovimiento <= :hasta
            ORDER BY m.fechaMovimiento DESC, m.idMovimiento DESC
            """)
    List<MovimientoInventario> buscarKardexEnRango(
            @Param("idProducto") Integer idProducto,
            @Param("tipoMovimiento") TipoMovimiento tipoMovimiento,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta
    );
}
