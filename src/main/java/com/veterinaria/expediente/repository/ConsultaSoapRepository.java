package com.veterinaria.expediente.repository;

import com.veterinaria.expediente.entity.ConsultaSoap;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConsultaSoapRepository extends JpaRepository<ConsultaSoap, Integer> {

    /** Si la cita ya tiene su consulta (solo se permite una por cita). */
    boolean existsByCitaIdCita(Integer idCita);

    /** Consulta de una cita. */
    Optional<ConsultaSoap> findByCitaIdCita(Integer idCita);

    /** Historial de consultas de una mascota, de la más reciente a la más antigua (con su veterinario, sin N+1). */
    @EntityGraph(attributePaths = {"veterinario", "cita"})
    List<ConsultaSoap> findByMascotaIdMascotaOrderByFechaConsultaDescIdConsultaDesc(Integer idMascota);
}
