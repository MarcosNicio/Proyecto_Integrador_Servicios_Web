package com.veterinaria.expediente.repository;

import com.veterinaria.expediente.entity.RecetaMedica;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RecetaMedicaRepository extends JpaRepository<RecetaMedica, Integer> {

    /** Recetas de una consulta. */
    List<RecetaMedica> findByConsultaIdConsultaOrderByIdRecetaAsc(Integer idConsulta);

    /** Recetas de varias consultas en una sola consulta (evita N+1 en el historial). */
    List<RecetaMedica> findByConsultaIdConsultaInOrderByIdRecetaAsc(Collection<Integer> idsConsulta);
}
