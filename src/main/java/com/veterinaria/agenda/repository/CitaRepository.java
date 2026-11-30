package com.veterinaria.agenda.repository;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

// Repositorio Spring Data JPA para la tabla CITAS (100% métodos derivados, sin @Query).
// Aprovecha los índices idx_citas_fecha, idx_citas_veterinario_fecha,
// idx_citas_consultorio_fecha e idx_citas_mascota definidos en veterinaria_db.sql.
public interface CitaRepository extends JpaRepository<Cita, Integer> {

    // Obtiene el detalle completo de una cita por ID cargando en una sola consulta
    // mascota, cliente propietario, servicio, veterinario y consultorio (con su tipo) para evitar N+1.
    @EntityGraph(attributePaths = {
            "mascota", "mascota.cliente", "servicio", "veterinario",
            "consultorio", "consultorio.tipoConsultorio"
    })
    Optional<Cita> findByIdCita(Integer idCita);

    // Obtiene una cita aplicando bloqueo pesimista a nivel de fila (SELECT ... FOR UPDATE)
    // para evitar condiciones de carrera en transiciones de estado y asignación de consultorio.
    // No usa @EntityGraph porque PostgreSQL rechaza FOR UPDATE sobre el lado nulo de un OUTER JOIN.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Cita> findWithLockByIdCita(Integer idCita);

    // Obtiene todas las citas cuyo inicio cae en el rango semiabierto [inicioRango, finRango),
    // ordenadas cronológicamente por inicio y luego por ID (usa idx_citas_fecha).
    // Los filtros opcionales adicionales se aplican en RecepcionService.
    @EntityGraph(attributePaths = {
            "mascota", "mascota.cliente", "servicio", "veterinario",
            "consultorio", "consultorio.tipoConsultorio"
    })
    List<Cita> findByFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThanOrderByFechaHoraInicioAscIdCitaAsc(
            LocalDateTime inicioRango,
            LocalDateTime finRango
    );

    // Obtiene todas las citas de las mascotas pertenecientes a un cliente, ordenadas cronológicamente.
    @EntityGraph(attributePaths = {
            "mascota", "mascota.cliente", "servicio", "veterinario",
            "consultorio", "consultorio.tipoConsultorio"
    })
    List<Cita> findByMascotaClienteIdClienteOrderByFechaHoraInicioAscIdCitaAsc(Integer idCliente);

    // Obtiene todas las citas asignadas a un veterinario, ordenadas cronológicamente (usa idx_citas_veterinario_fecha).
    @EntityGraph(attributePaths = {
            "mascota", "mascota.cliente", "servicio", "veterinario",
            "consultorio", "consultorio.tipoConsultorio"
    })
    List<Cita> findByVeterinarioIdPersonalOrderByFechaHoraInicioAscIdCitaAsc(Integer idVeterinario);

    // Obtiene todas las citas de una mascota específica, ordenadas cronológicamente (usa idx_citas_mascota).
    @EntityGraph(attributePaths = {
            "mascota", "mascota.cliente", "servicio", "veterinario",
            "consultorio", "consultorio.tipoConsultorio"
    })
    List<Cita> findByMascotaIdMascotaOrderByFechaHoraInicioAscIdCitaAsc(Integer idMascota);

    // Obtiene las citas en un estado específico ordenadas por hora de llegada (quien lleva más tiempo esperando primero).
    // Pensado para la vista de sala de espera (EN_SALA_ESPERA), aprovechando idx_citas_estado_hora_llegada.
    @EntityGraph(attributePaths = {
            "mascota", "mascota.cliente", "servicio", "veterinario",
            "consultorio", "consultorio.tipoConsultorio"
    })
    List<Cita> findByEstadoOrderByHoraLlegadaAscIdCitaAsc(EstadoCita estado);

    // Verifica si un consultorio tiene otra cita activa (excluyendo estados que liberan horario como CANCELADA y NO_SHOW)
    // que se encime con [inicio, fin). Dos citas consecutivas (ej. 10:00-10:30 y 10:30-11:00) no se consideran traslapadas.
    boolean existsByConsultorioIdConsultorioAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
            Integer idConsultorio,
            Collection<EstadoCita> estadosExcluidos,
            LocalDateTime fin,
            LocalDateTime inicio
    );

    // Verifica traslape de consultorio excluyendo tanto estados liberadores (CANCELADA, NO_SHOW) como el ID de la propia cita.
    boolean existsByConsultorioIdConsultorioAndEstadoNotInAndIdCitaNotAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
            Integer idConsultorio,
            Collection<EstadoCita> estadosExcluidos,
            Integer idCitaExcluir,
            LocalDateTime fin,
            LocalDateTime inicio
    );

    // Verifica si el veterinario ya tiene otra cita distinta en un estado específico (ej. EN_ATENCION).
    boolean existsByVeterinarioIdPersonalAndEstadoAndIdCitaNot(
            Integer idVeterinario,
            EstadoCita estado,
            Integer idCita
    );

    // Verifica si el consultorio ya tiene otra cita distinta en un estado específico (ej. EN_ATENCION).
    boolean existsByConsultorioIdConsultorioAndEstadoAndIdCitaNot(
            Integer idConsultorio,
            EstadoCita estado,
            Integer idCita
    );

    // Citas del veterinario que ocupan su agenda y se encilman con [inicioRango, finRango).
    // Se excluyen los estados que liberan el horario (CANCELADA y NO_SHOW). Lo usa el motor de disponibilidad.
    List<Cita> findByVeterinarioIdPersonalAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
            Integer idVeterinario,
            Collection<EstadoCita> estadosExcluidos,
            LocalDateTime finRango,
            LocalDateTime inicioRango
    );

    // Citas que ocupan algun consultorio de un tipo y se encilman con [inicioRango, finRango).
    // Las citas sin consultorio asignado no entran (no ocupan ninguno). Lo usa el motor de disponibilidad.
    @EntityGraph(attributePaths = {"consultorio"})
    List<Cita> findByConsultorioTipoConsultorioIdTipoConsultorioAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
            Integer idTipoConsultorio,
            Collection<EstadoCita> estadosExcluidos,
            LocalDateTime finRango,
            LocalDateTime inicioRango
    );
}
