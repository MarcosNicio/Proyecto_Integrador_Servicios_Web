package com.veterinaria.expediente.service;

import com.veterinaria.clientes.entity.AntecedenteClinico;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.repository.AntecedenteClinicoRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.clientes.service.ValidadorAccesoCliente;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO.AplicacionResponse;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO.RecetaResponse;
import com.veterinaria.expediente.dto.ExpedienteMascotaResponseDTO;
import com.veterinaria.expediente.dto.ExpedienteMascotaResponseDTO.AntecedenteResumen;
import com.veterinaria.expediente.dto.ExpedienteMascotaResponseDTO.ConsultaHistorial;
import com.veterinaria.expediente.dto.ExpedienteMascotaResponseDTO.MascotaResumen;
import com.veterinaria.expediente.dto.ExpedienteMascotaResponseDTO.PuntoPeso;
import com.veterinaria.expediente.entity.CarnetVacunacion;
import com.veterinaria.expediente.entity.ConsultaSoap;
import com.veterinaria.expediente.entity.RecetaMedica;
import com.veterinaria.expediente.repository.CarnetVacunacionRepository;
import com.veterinaria.expediente.repository.ConsultaSoapRepository;
import com.veterinaria.expediente.repository.RecetaMedicaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Consulta del historial clínico de una mascota.
 */
@Service
@RequiredArgsConstructor
public class ExpedienteService {

    private final MascotaRepository mascotaRepository;
    private final AntecedenteClinicoRepository antecedenteRepository;
    private final ConsultaSoapRepository consultaRepository;
    private final RecetaMedicaRepository recetaRepository;
    private final CarnetVacunacionRepository carnetRepository;
    private final ValidadorAccesoCliente validadorAccesoCliente;
    private final ExpedienteMapper mapper;

    /**
     * Historial completo de la mascota. Un CLIENTE solo ve el de sus propias mascotas.
     * Hace una consulta por tabla (no una por consulta médica).
     */
    @Transactional(readOnly = true)
    public ExpedienteMascotaResponseDTO obtenerPorMascota(Integer idMascota) {
        Mascota mascota = mascotaRepository.findById(idMascota)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la mascota con ID: " + idMascota));
        validadorAccesoCliente.validarAccesoAMascota(mascota);

        List<ConsultaSoap> consultas = consultaRepository.findByMascotaIdMascotaOrderByFechaConsultaDescIdConsultaDesc(idMascota);
        List<CarnetVacunacion> carnet = carnetRepository.findByMascotaIdMascotaOrderByFechaAplicacionDescIdCarnetDesc(idMascota);

        List<Integer> idsConsulta = consultas.stream().map(ConsultaSoap::getIdConsulta).toList();
        Map<Integer, List<RecetaResponse>> recetasPorConsulta = idsConsulta.isEmpty() ? Map.of()
                : recetaRepository.findByConsultaIdConsultaInOrderByIdRecetaAsc(idsConsulta).stream()
                .collect(Collectors.groupingBy(r -> r.getConsulta().getIdConsulta(),
                        Collectors.mapping(mapper::aRecetaResponse, Collectors.toList())));
        Map<Integer, List<AplicacionResponse>> aplicacionesPorConsulta = carnet.stream()
                .filter(c -> c.getConsulta() != null)
                .collect(Collectors.groupingBy(c -> c.getConsulta().getIdConsulta(),
                        Collectors.mapping(mapper::aAplicacionResponse, Collectors.toList())));

        List<ConsultaHistorial> historial = consultas.stream().map(c -> ConsultaHistorial.builder()
                .idConsulta(c.getIdConsulta())
                .idCita(c.getCita().getIdCita())
                .fechaConsulta(c.getFechaConsulta())
                .idVeterinario(c.getVeterinario().getIdPersonal())
                .nombreVeterinario((c.getVeterinario().getNombre() + " " + c.getVeterinario().getApellidos()).trim())
                .motivoConsulta(c.getMotivoConsulta())
                .pesoKg(c.getPesoKg())
                .temperaturaC(c.getTemperaturaC())
                .frecuenciaCardiaca(c.getFrecuenciaCardiaca())
                .frecuenciaRespiratoria(c.getFrecuenciaRespiratoria())
                .diagnostico(c.getDiagnostico())
                .observacionesPlan(c.getObservacionesPlan())
                .recetas(recetasPorConsulta.getOrDefault(c.getIdConsulta(), List.of()))
                .aplicaciones(aplicacionesPorConsulta.getOrDefault(c.getIdConsulta(), List.of()))
                .build()).toList();

        // Curva de peso: de la consulta más antigua a la más reciente
        List<PuntoPeso> curvaPeso = new ArrayList<>(consultas.stream().filter(c -> c.getPesoKg() != null)
                .map(c -> PuntoPeso.builder().fecha(c.getFechaConsulta()).pesoKg(c.getPesoKg()).build()).toList());
        Collections.reverse(curvaPeso);

        List<AntecedenteResumen> antecedentes = antecedenteRepository
                .findByMascotaIdMascotaOrderByFechaRegistroDesc(idMascota).stream().map(this::aAntecedente).toList();

        return ExpedienteMascotaResponseDTO.builder()
                .mascota(MascotaResumen.builder().idMascota(mascota.getIdMascota()).nombre(mascota.getNombre())
                        .especie(mascota.getEspecie()).raza(mascota.getRaza()).sexo(mascota.getSexo())
                        .fechaNacimiento(mascota.getFechaNacimiento()).pesoActualKg(mascota.getPesoActualKg())
                        .esterilizado(mascota.getEsterilizado()).activo(mascota.getActivo()).build())
                .antecedentes(antecedentes)
                .consultas(historial)
                .carnet(carnet.stream().map(mapper::aAplicacionResponse).toList())
                .curvaPeso(curvaPeso)
                .build();
    }

    private AntecedenteResumen aAntecedente(AntecedenteClinico a) {
        return AntecedenteResumen.builder().idAntecedente(a.getIdAntecedente()).tipo(a.getTipo())
                .descripcion(a.getDescripcion()).fechaRegistro(a.getFechaRegistro()).build();
    }
}
