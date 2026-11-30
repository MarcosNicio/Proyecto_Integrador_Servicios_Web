package com.veterinaria.agenda.service;

import com.veterinaria.agenda.dto.DisponibilidadResponseDTO;
import com.veterinaria.agenda.dto.SlotDisponibleDTO;
import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.Consultorio;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.entity.HorarioClinica;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.agenda.repository.ConsultorioRepository;
import com.veterinaria.agenda.repository.HorarioClinicaRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ConflictException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.personal.entity.BloqueoDisponibilidad;
import com.veterinaria.personal.entity.HorarioPersonal;
import com.veterinaria.personal.entity.Personal;
import com.veterinaria.personal.repository.BloqueoDisponibilidadRepository;
import com.veterinaria.personal.repository.HorarioPersonalRepository;
import com.veterinaria.personal.repository.PersonalRepository;
import com.veterinaria.servicios.entity.Servicio;
import com.veterinaria.servicios.repository.ServicioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Motor de disponibilidad de la agenda: calcula los horarios libres de un veterinario para un
 * servicio en una fecha.
 * <p>
 * Pasos: (1) la clínica debe abrir ese día; (2) se toman los turnos del veterinario recortados al
 * horario de la clínica; (3) se restan sus bloqueos; (4) se restan sus citas activas;
 * (5) se parten los huecos libres en horarios de la duración del servicio; (6) se descartan los
 * horarios que ya pasaron y los que no tienen un consultorio libre del tipo que pide el servicio.
 */
@Service
@RequiredArgsConstructor
public class DisponibilidadService {

    /** Estados de cita que ya no ocupan el horario. */
    private static final Set<EstadoCita> ESTADOS_QUE_LIBERAN = Set.of(EstadoCita.CANCELADA, EstadoCita.NO_SHOW);

    private final PersonalRepository personalRepository;
    private final ServicioRepository servicioRepository;
    private final HorarioClinicaRepository horarioClinicaRepository;
    private final HorarioPersonalRepository horarioPersonalRepository;
    private final BloqueoDisponibilidadRepository bloqueoRepository;
    private final ConsultorioRepository consultorioRepository;
    private final CitaRepository citaRepository;

    /** Rango de tiempo [inicio, fin) usado internamente para restar ocupaciones. */
    private record Intervalo(LocalDateTime inicio, LocalDateTime fin) {
    }

    /**
     * Calcula los horarios libres de {@code veterinarioId} para {@code servicioId} el {@code fecha}.
     */
    @Transactional(readOnly = true)
    public DisponibilidadResponseDTO calcular(Integer veterinarioId, Integer servicioId, LocalDate fecha) {
        if (fecha.isBefore(LocalDate.now())) {
            throw new BusinessException("No se puede consultar disponibilidad de una fecha pasada");
        }
        Personal veterinario = obtenerVeterinarioActivo(veterinarioId);
        Servicio servicio = obtenerServicioActivo(servicioId);

        List<SlotDisponibleDTO> slots = new ArrayList<>();
        String motivo = calcularSlots(veterinario, servicio, fecha, slots);

        return DisponibilidadResponseDTO.builder()
                .veterinarioId(veterinario.getIdPersonal())
                .nombreVeterinario(veterinario.getNombre() + " " + veterinario.getApellidos())
                .servicioId(servicio.getIdServicio())
                .nombreServicio(servicio.getNombre())
                .fecha(fecha)
                .duracionMinutos(servicio.getDuracionMinutos())
                .slots(slots)
                .motivoSinHorarios(slots.isEmpty() ? motivo : null)
                .build();
    }

    /**
     * Llena {@code slots} y devuelve el motivo por el que quedó vacío (o {@code null} si hay horarios).
     */
    private String calcularSlots(Personal veterinario, Servicio servicio, LocalDate fecha,
                                 List<SlotDisponibleDTO> slots) {
        Huecos huecos = huecosLibres(veterinario, fecha, null);
        if (huecos.motivo() != null) {
            return huecos.motivo();
        }
        List<Intervalo> libres = huecos.libres();
        LocalDateTime inicioDia = fecha.atStartOfDay();
        LocalDateTime finDia = fecha.plusDays(1).atStartOfDay();

        // Consultorios del tipo que pide el servicio (si el servicio no pide tipo, no se filtra)
        Integer idTipo = servicio.getIdTipoConsultorio();
        List<Consultorio> consultorios = List.of();
        List<Cita> citasConsultorios = List.of();
        if (idTipo != null) {
            consultorios = consultorioRepository
                    .findByTipoConsultorioIdTipoConsultorioAndActivoTrueOrderByNombreAsc(idTipo);
            if (consultorios.isEmpty()) {
                return "No hay consultorios activos del tipo que requiere el servicio";
            }
            citasConsultorios = citaRepository
                    .findByConsultorioTipoConsultorioIdTipoConsultorioAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                            idTipo, ESTADOS_QUE_LIBERAN, finDia, inicioDia);
        }

        // Cada hueco se parte en horarios de la duración del servicio, empezando donde empieza el hueco
        long duracion = servicio.getDuracionMinutos();
        LocalDateTime ahora = LocalDateTime.now();
        boolean habiaHuecos = false;
        for (Intervalo hueco : libres) {
            LocalDateTime inicio = hueco.inicio();
            while (!inicio.plusMinutes(duracion).isAfter(hueco.fin())) {
                LocalDateTime fin = inicio.plusMinutes(duracion);
                habiaHuecos = true;
                if (inicio.isAfter(ahora)
                        && hayConsultorioLibre(idTipo, consultorios, citasConsultorios, inicio, fin)) {
                    slots.add(new SlotDisponibleDTO(inicio.toLocalTime(), fin.toLocalTime()));
                }
                inicio = fin;
            }
        }
        slots.sort((a, b) -> a.getHoraInicio().compareTo(b.getHoraInicio()));

        if (!slots.isEmpty()) {
            return null;
        }
        return habiaHuecos
                ? "No hay horarios libres: ya pasaron o no hay consultorio libre"
                : "No hay horarios libres: el veterinario no tiene un hueco suficiente para este servicio";
    }

    /** Huecos libres del veterinario en un día, o el motivo por el que no tiene ninguno. */
    private record Huecos(List<Intervalo> libres, String motivo) {
    }

    /**
     * Turnos del veterinario recortados al horario de la clínica, menos sus bloqueos y citas activas.
     * Si el día no se puede atender, {@code motivo} explica por qué.
     */
    private Huecos huecosLibres(Personal veterinario, LocalDate fecha, Integer idCitaExcluir) {
        int dia = fecha.getDayOfWeek().getValue() % 7; // 0 = domingo ... 6 = sábado
        HorarioClinica clinica = horarioClinicaRepository.findByDiaSemana(dia).orElse(null);
        if (clinica == null || !Boolean.TRUE.equals(clinica.getLaborable())) {
            return new Huecos(null, "La clínica no abre ese día");
        }

        List<HorarioPersonal> turnos = horarioPersonalRepository
                .findByPersonalIdPersonalAndDiaSemanaOrderByHoraInicioAsc(veterinario.getIdPersonal(), dia);
        if (turnos.isEmpty()) {
            return new Huecos(null, "El veterinario no tiene turno ese día");
        }

        // Huecos del veterinario: cada turno recortado al horario de la clínica
        List<Intervalo> libres = new ArrayList<>();
        for (HorarioPersonal turno : turnos) {
            LocalTime desde = turno.getHoraInicio().isAfter(clinica.getHoraApertura())
                    ? turno.getHoraInicio() : clinica.getHoraApertura();
            LocalTime hasta = turno.getHoraFin().isBefore(clinica.getHoraCierre())
                    ? turno.getHoraFin() : clinica.getHoraCierre();
            if (desde.isBefore(hasta)) {
                libres.add(new Intervalo(fecha.atTime(desde), fecha.atTime(hasta)));
            }
        }
        if (libres.isEmpty()) {
            return new Huecos(null, "El turno del veterinario queda fuera del horario de la clínica");
        }

        LocalDateTime inicioDia = fecha.atStartOfDay();
        LocalDateTime finDia = fecha.plusDays(1).atStartOfDay();

        // Se restan los bloqueos y las citas activas del veterinario
        for (BloqueoDisponibilidad bloqueo : bloqueoRepository
                .buscarEncimados(veterinario.getIdPersonal(), inicioDia, finDia)) {
            libres = restar(libres, new Intervalo(bloqueo.getFechaInicio(), bloqueo.getFechaFin()));
        }
        for (Cita cita : citaRepository
                .findByVeterinarioIdPersonalAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                        veterinario.getIdPersonal(), ESTADOS_QUE_LIBERAN, finDia, inicioDia)) {
            if (idCitaExcluir != null && idCitaExcluir.equals(cita.getIdCita())) {
                continue; // al reagendar, la cita no choca con su propio horario actual
            }
            libres = restar(libres, new Intervalo(cita.getFechaHoraInicio(), cita.getFechaHoraFin()));
        }
        return new Huecos(libres, null);
    }

    /**
     * Comprueba que el veterinario puede atender el servicio en [inicio, fin) y elige el consultorio.
     * <p>
     * Lo usa el agendado de citas dentro de su transacción, con la fila del veterinario ya bloqueada.
     * Bloquea además los consultorios activos del tipo (en orden de ID, para no provocar interbloqueos)
     * y devuelve el primero que esté libre, o {@code null} si el servicio no pide tipo de consultorio.
     *
     * @throws ConflictException si el horario ya no está disponible o no queda consultorio libre
     */
    public Consultorio comprobarHorarioYElegirConsultorio(Personal veterinario, Servicio servicio,
                                                          LocalDateTime inicio, LocalDateTime fin) {
        return comprobarHorarioYElegirConsultorio(veterinario, servicio, inicio, fin, null, null);
    }

    /**
     * Igual que la anterior pero para mover una cita existente: {@code idCitaExcluir} es la cita que se
     * mueve (no cuenta como ocupación) y {@code idConsultorioPreferido} es su consultorio actual, que se
     * conserva si sigue libre en el nuevo horario.
     */
    public Consultorio comprobarHorarioYElegirConsultorio(Personal veterinario, Servicio servicio,
                                                          LocalDateTime inicio, LocalDateTime fin,
                                                          Integer idCitaExcluir, Integer idConsultorioPreferido) {
        if (!inicio.toLocalDate().equals(fin.toLocalDate())) {
            throw new ConflictException("La cita no puede cruzar la medianoche");
        }
        Huecos huecos = huecosLibres(veterinario, inicio.toLocalDate(), idCitaExcluir);
        if (huecos.motivo() != null) {
            throw new ConflictException(huecos.motivo());
        }
        boolean cabe = huecos.libres().stream()
                .anyMatch(h -> !inicio.isBefore(h.inicio()) && !fin.isAfter(h.fin()));
        if (!cabe) {
            throw new ConflictException("El veterinario no está disponible en ese horario");
        }

        Integer idTipo = servicio.getIdTipoConsultorio();
        if (idTipo == null) {
            return null;
        }
        List<Consultorio> candidatos = new ArrayList<>(consultorioRepository.findActivosDelTipoParaReservar(idTipo));
        if (idConsultorioPreferido != null) {
            candidatos.sort((a, b) -> Boolean.compare(
                    b.getIdConsultorio().equals(idConsultorioPreferido), a.getIdConsultorio().equals(idConsultorioPreferido)));
        }
        for (Consultorio consultorio : candidatos) {
            boolean ocupado = idCitaExcluir == null
                    ? citaRepository
                    .existsByConsultorioIdConsultorioAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                            consultorio.getIdConsultorio(), ESTADOS_QUE_LIBERAN, fin, inicio)
                    : citaRepository
                    .existsByConsultorioIdConsultorioAndEstadoNotInAndIdCitaNotAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                            consultorio.getIdConsultorio(), ESTADOS_QUE_LIBERAN, idCitaExcluir, fin, inicio);
            if (!ocupado) {
                return consultorio;
            }
        }
        throw new ConflictException("No hay consultorio libre del tipo que requiere el servicio en ese horario");
    }

    /** Si el servicio no pide tipo de consultorio siempre hay lugar; si lo pide, debe haber alguno libre. */
    private boolean hayConsultorioLibre(Integer idTipo, List<Consultorio> consultorios, List<Cita> citas,
                                        LocalDateTime inicio, LocalDateTime fin) {
        if (idTipo == null) {
            return true;
        }
        for (Consultorio consultorio : consultorios) {
            boolean ocupado = citas.stream().anyMatch(c ->
                    c.getConsultorio().getIdConsultorio().equals(consultorio.getIdConsultorio())
                            && c.getFechaHoraInicio().isBefore(fin)
                            && c.getFechaHoraFin().isAfter(inicio));
            if (!ocupado) {
                return true;
            }
        }
        return false;
    }

    /** Resta {@code ocupado} de cada hueco libre; un hueco puede partirse en dos. */
    private List<Intervalo> restar(List<Intervalo> libres, Intervalo ocupado) {
        List<Intervalo> resultado = new ArrayList<>();
        for (Intervalo hueco : libres) {
            if (!ocupado.inicio().isBefore(hueco.fin()) || !ocupado.fin().isAfter(hueco.inicio())) {
                resultado.add(hueco); // no se tocan
                continue;
            }
            if (ocupado.inicio().isAfter(hueco.inicio())) {
                resultado.add(new Intervalo(hueco.inicio(), ocupado.inicio()));
            }
            if (ocupado.fin().isBefore(hueco.fin())) {
                resultado.add(new Intervalo(ocupado.fin(), hueco.fin()));
            }
        }
        return resultado;
    }

    Personal obtenerVeterinarioActivo(Integer id) {
        Personal personal = personalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el veterinario con ID: " + id));
        if (personal.getUsuario().getRol() != Rol.VETERINARIO) {
            throw new BusinessException("La persona indicada no es veterinario");
        }
        if (!Boolean.TRUE.equals(personal.getUsuario().getActivo())) {
            throw new BusinessException("El veterinario está dado de baja");
        }
        return personal;
    }

    Servicio obtenerServicioActivo(Integer id) {
        Servicio servicio = servicioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el servicio con ID: " + id));
        if (!Boolean.TRUE.equals(servicio.getActivo())) {
            throw new BusinessException("El servicio no está activo");
        }
        return servicio;
    }
}
