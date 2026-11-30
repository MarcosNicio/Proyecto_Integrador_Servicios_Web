package com.veterinaria.expediente.repository;

import com.veterinaria.expediente.entity.CarnetVacunacion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CarnetVacunacionRepository extends JpaRepository<CarnetVacunacion, Integer> {

    /** Carnet de una mascota, de la aplicación más reciente a la más antigua. */
    List<CarnetVacunacion> findByMascotaIdMascotaOrderByFechaAplicacionDescIdCarnetDesc(Integer idMascota);

    /** Registros de carnet de una consulta. */
    List<CarnetVacunacion> findByConsultaIdConsultaOrderByIdCarnetAsc(Integer idConsulta);
}
