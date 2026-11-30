package com.veterinaria.notificaciones.repository;

import com.veterinaria.notificaciones.entity.CanalNotificacion;
import com.veterinaria.notificaciones.entity.EstadoNotificacion;
import com.veterinaria.notificaciones.entity.Notificacion;
import com.veterinaria.notificaciones.entity.TipoNotificacion;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

// Repositorio Spring Data JPA para la tabla NOTIFICACIONES.
// Aprovecha los indices idx_notificaciones_usuario e idx_notificaciones_pendientes
// definidos en database/veterinaria_db.sql y evita consultas N+1 mediante @EntityGraph.
public interface NotificacionRepository extends JpaRepository<Notificacion, Integer> {

    // Obtiene las notificaciones visibles para un usuario en un canal y estado especificos.
    // Se utiliza en el portal del cliente filtrando exclusivamente canal = IN_APP y estado = ENVIADA,
    // ordenadas de la mas reciente a la mas antigua.
    @EntityGraph(attributePaths = {"usuario"})
    List<Notificacion> findByUsuarioIdUsuarioAndCanalAndEstadoOrderByFechaEnvioDescIdNotificacionDesc(
            Integer idUsuario,
            CanalNotificacion canal,
            EstadoNotificacion estado
    );

    // Obtiene todo el historial de notificaciones de un usuario sin restringir canal ni estado
    // (uso administrativo para auditoria de envios IN_APP, EMAIL, PENDIENTE y FALLIDA).
    @EntityGraph(attributePaths = {"usuario"})
    List<Notificacion> findByUsuarioIdUsuarioOrderByIdNotificacionDesc(Integer idUsuario);

    // Lista todas las notificaciones registradas en el sistema ordenadas de la mas reciente a la mas antigua.
    @EntityGraph(attributePaths = {"usuario"})
    List<Notificacion> findAllByOrderByIdNotificacionDesc();

    // Recupera notificaciones programadas cuyo estado coincide (ej. PENDIENTE) y cuya fecha_programada
    // ya alcanzo o supero el momento de corte (usa idx_notificaciones_pendientes).
    @EntityGraph(attributePaths = {"usuario"})
    List<Notificacion> findByEstadoAndFechaProgramadaLessThanEqualOrderByFechaProgramadaAscIdNotificacionAsc(
            EstadoNotificacion estado,
            LocalDateTime fechaCorte
    );

    // Verifica si ya existe una notificacion para el usuario, tipo y canal que contenga una referencia
    // identificadora en el mensaje y cuyo estado sea distinto al excluido (ej. distinto de FALLIDA).
    // Garantiza idempotencia en RecordatorioScheduler evitando avisos duplicados.
    boolean existsByUsuarioIdUsuarioAndTipoAndCanalAndMensajeContainingAndEstadoNot(
            Integer idUsuario,
            TipoNotificacion tipo,
            CanalNotificacion canal,
            String referencia,
            EstadoNotificacion estadoExcluido
    );

    // Cuenta las notificaciones de un usuario filtradas por canal y estado.
    long countByUsuarioIdUsuarioAndCanalAndEstado(
            Integer idUsuario,
            CanalNotificacion canal,
            EstadoNotificacion estado
    );
}
