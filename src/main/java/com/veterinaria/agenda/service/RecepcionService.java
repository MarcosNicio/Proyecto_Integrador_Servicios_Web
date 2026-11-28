package com.veterinaria.agenda.service;

import com.veterinaria.agenda.dto.CitaRecepcionResponseDTO;
import com.veterinaria.agenda.dto.ResumenEstadosRecepcionDTO;
import com.veterinaria.agenda.dto.TableroRecepcionResponseDTO;
import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.Consultorio;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ForbiddenException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.personal.entity.Personal;
import com.veterinaria.personal.repository.PersonalRepository;
import com.veterinaria.servicios.entity.Servicio;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

// Servicio de lógica de negocio para el módulo de recepción (gestión diaria y sala de espera).
// Encapsula las consultas del tablero diario, listados filtrados, detalle con control de
// pertenencia por rol y (en el siguiente paso) la máquina de estados operativa sobre CITAS.
@Service
@RequiredArgsConstructor
public class RecepcionService {

    // Mensaje estándar cuando un cliente intenta consultar una cita que no pertenece a sus mascotas
    public static final String MENSAJE_SIN_PERMISO_CITA = "No tienes permiso para acceder a las citas de otro cliente";

    // Repositorio JPA de citas con consultas derivadas y EntityGraph
    private final CitaRepository citaRepository;

    // Repositorio JPA de usuarios para resolver el perfil autenticado desde el token JWT
    private final UsuarioRepository usuarioRepository;

    // Repositorio JPA de clientes para resolver el perfil cuando consulta un rol CLIENTE
    private final ClienteRepository clienteRepository;

    // Repositorio JPA de personal para resolver el perfil cuando consulta un rol VETERINARIO
    private final PersonalRepository personalRepository;

    // MÉTODOS PÚBLICOS DE CONSULTA - TABLERO Y LISTADOS DE RECEPCIÓN

    // Obtiene el tablero diario de recepción para una fecha específica (por defecto hoy),
    // incluyendo los contadores por estado y el listado cronológico de citas de la jornada.
    // Permite filtrar opcionalmente por veterinario asignado.
    @Transactional(readOnly = true)
    public TableroRecepcionResponseDTO obtenerTableroDiario(LocalDate fecha, Integer idVeterinario) {
        LocalDate fechaConsulta = (fecha != null) ? fecha : LocalDate.now();
        LocalDateTime inicioDia = fechaConsulta.atStartOfDay();
        LocalDateTime finDia = fechaConsulta.plusDays(1).atStartOfDay();

        List<Cita> citasDelDia = citaRepository
                .findByFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThanOrderByFechaHoraInicioAscIdCitaAsc(
                        inicioDia, finDia
                );

        List<Cita> citasFiltradas = citasDelDia.stream()
                .filter(c -> idVeterinario == null || c.getVeterinario().getIdPersonal().equals(idVeterinario))
                .toList();

        ResumenEstadosRecepcionDTO resumen = construirResumenEstados(citasFiltradas);
        List<CitaRecepcionResponseDTO> citasDTO = citasFiltradas.stream()
                .map(this::mapearADTO)
                .toList();

        return TableroRecepcionResponseDTO.builder()
                .fecha(fechaConsulta)
                .resumen(resumen)
                .citas(citasDTO)
                .build();
    }

    // Lista los pacientes actualmente en sala de espera (EN_SALA_ESPERA),
    // ordenados por hora de llegada ascendente (quien lleva más tiempo esperando primero).
    // Permite filtrar opcionalmente por veterinario asignado.
    @Transactional(readOnly = true)
    public List<CitaRecepcionResponseDTO> obtenerSalaEspera(Integer idVeterinario) {
        return citaRepository.findByEstadoOrderByHoraLlegadaAscIdCitaAsc(EstadoCita.EN_SALA_ESPERA).stream()
                .filter(c -> idVeterinario == null || c.getVeterinario().getIdPersonal().equals(idVeterinario))
                .map(this::mapearADTO)
                .toList();
    }

    // Lista citas para el panel de recepción con filtros opcionales combinables.
    // Siempre acota la consulta base en PostgreSQL (por rango de fechas, mascota o veterinario)
    // para aprovechar los índices y evitar lecturas completas de la tabla CITAS.
    @Transactional(readOnly = true)
    public List<CitaRecepcionResponseDTO> listarCitas(
            LocalDate fecha,
            LocalDate desde,
            LocalDate hasta,
            EstadoCita estado,
            Integer idVeterinario,
            Integer idConsultorio,
            Integer idMascota) {
        validarRangoFechas(fecha, desde, hasta);

        List<Cita> citasBase = obtenerCitasBaseAcotadas(fecha, desde, hasta, idVeterinario, idMascota);

        return citasBase.stream()
                .filter(c -> cumpleFiltroFechas(c, fecha, desde, hasta))
                .filter(c -> estado == null || c.getEstado() == estado)
                .filter(c -> idVeterinario == null || c.getVeterinario().getIdPersonal().equals(idVeterinario))
                .filter(c -> idConsultorio == null
                        || (c.getConsultorio() != null && c.getConsultorio().getIdConsultorio().equals(idConsultorio)))
                .filter(c -> idMascota == null || c.getMascota().getIdMascota().equals(idMascota))
                .map(this::mapearADTO)
                .toList();
    }

    // Obtiene el detalle completo de una cita por su identificador.
    // Si el usuario autenticado es CLIENTE, verifica que la mascota pertenezca a su perfil.
    @Transactional(readOnly = true)
    public CitaRecepcionResponseDTO obtenerDetallePorId(Integer idCita, Authentication authentication) {
        Cita cita = citaRepository.findByIdCita(idCita)
                .orElseThrow(() -> new ResourceNotFoundException("Cita no encontrada con ID: " + idCita));

        Usuario usuario = obtenerUsuarioAutenticado(authentication);
        if (usuario.getRol() == Rol.CLIENTE) {
            Integer idUsuarioPropietario = cita.getMascota().getCliente().getIdUsuario();
            if (!Objects.equals(idUsuarioPropietario, usuario.getIdUsuario())) {
                throw new ForbiddenException(MENSAJE_SIN_PERMISO_CITA);
            }
        }

        return mapearADTO(cita);
    }

    // Lista las citas propias del usuario autenticado según su rol:
    // - CLIENTE: citas de sus mascotas registradas.
    // - VETERINARIO: citas asignadas a su perfil de personal.
    // Permite filtrar opcionalmente por fecha exacta, rango desde/hasta y estado.
    @Transactional(readOnly = true)
    public List<CitaRecepcionResponseDTO> listarMisCitas(
            LocalDate fecha,
            LocalDate desde,
            LocalDate hasta,
            EstadoCita estado,
            Authentication authentication) {
        validarRangoFechas(fecha, desde, hasta);

        Usuario usuario = obtenerUsuarioAutenticado(authentication);
        List<Cita> citasBase;

        if (usuario.getRol() == Rol.CLIENTE) {
            Cliente cliente = clienteRepository.findByIdUsuario(usuario.getIdUsuario())
                    .orElseThrow(() -> new ResourceNotFoundException("Tu cuenta no tiene un perfil de cliente asociado"));
            citasBase = citaRepository
                    .findByMascotaClienteIdClienteOrderByFechaHoraInicioAscIdCitaAsc(cliente.getIdCliente());
        } else if (usuario.getRol() == Rol.VETERINARIO) {
            Personal veterinario = personalRepository.findByUsuarioIdUsuario(usuario.getIdUsuario())
                    .orElseThrow(() -> new ResourceNotFoundException("Tu cuenta no tiene un perfil de personal asociado"));
            citasBase = citaRepository
                    .findByVeterinarioIdPersonalOrderByFechaHoraInicioAscIdCitaAsc(veterinario.getIdPersonal());
        } else {
            throw new ForbiddenException("Solo clientes y veterinarios pueden consultar sus citas propias");
        }

        return citasBase.stream()
                .filter(c -> cumpleFiltroFechas(c, fecha, desde, hasta))
                .filter(c -> estado == null || c.getEstado() == estado)
                .map(this::mapearADTO)
                .toList();
    }

    // MÉTODOS AUXILIARES INTERNOS

    // Selecciona la consulta derivada más específica del repositorio para acotar en PostgreSQL.
    private List<Cita> obtenerCitasBaseAcotadas(
            LocalDate fecha,
            LocalDate desde,
            LocalDate hasta,
            Integer idVeterinario,
            Integer idMascota) {
        if (fecha != null) {
            return citaRepository
                    .findByFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThanOrderByFechaHoraInicioAscIdCitaAsc(
                            fecha.atStartOfDay(), fecha.plusDays(1).atStartOfDay()
                    );
        }

        if (desde != null && hasta != null) {
            return citaRepository
                    .findByFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThanOrderByFechaHoraInicioAscIdCitaAsc(
                            desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay()
                    );
        }

        if (idMascota != null) {
            return citaRepository.findByMascotaIdMascotaOrderByFechaHoraInicioAscIdCitaAsc(idMascota);
        }

        if (idVeterinario != null) {
            return citaRepository.findByVeterinarioIdPersonalOrderByFechaHoraInicioAscIdCitaAsc(idVeterinario);
        }

        if (desde != null || hasta != null) {
            throw new BusinessException(
                    "Debes indicar tanto 'desde' como 'hasta' para consultar un rango de fechas sin filtro de mascota o veterinario"
            );
        }

        // Si no se envía ningún filtro de fecha ni entidad, acota por defecto a la jornada actual
        LocalDate hoy = LocalDate.now();
        return citaRepository
                .findByFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThanOrderByFechaHoraInicioAscIdCitaAsc(
                        hoy.atStartOfDay(), hoy.plusDays(1).atStartOfDay()
                );
    }

    // Valida que no se mezclen parámetros de fecha exacta con rango y que desde <= hasta.
    private void validarRangoFechas(LocalDate fecha, LocalDate desde, LocalDate hasta) {
        if (fecha != null && (desde != null || hasta != null)) {
            throw new BusinessException("No se puede combinar el parámetro 'fecha' con 'desde' o 'hasta'");
        }
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new BusinessException("La fecha 'desde' no puede ser posterior a la fecha 'hasta'");
        }
    }

    // Evalúa si la fecha de inicio de la cita cumple los filtros opcionales de fecha o rango.
    private boolean cumpleFiltroFechas(Cita cita, LocalDate fecha, LocalDate desde, LocalDate hasta) {
        LocalDate fechaCita = cita.getFechaHoraInicio().toLocalDate();
        if (fecha != null && !fechaCita.equals(fecha)) {
            return false;
        }
        if (desde != null && fechaCita.isBefore(desde)) {
            return false;
        }
        if (hasta != null && fechaCita.isAfter(hasta)) {
            return false;
        }
        return true;
    }

    // Resuelve el usuario autenticado a partir del correo almacenado en el contexto de seguridad JWT.
    private Usuario obtenerUsuarioAutenticado(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new ForbiddenException("No se pudo identificar al usuario autenticado");
        }
        return usuarioRepository.findByCorreo(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario autenticado no encontrado"));
    }

    // Calcula los contadores agrupados por estado para las tarjetas del tablero diario.
    private ResumenEstadosRecepcionDTO construirResumenEstados(List<Cita> citas) {
        long pendientes = 0;
        long enSalaEspera = 0;
        long enAtencion = 0;
        long completadas = 0;
        long canceladas = 0;
        long noShow = 0;

        for (Cita cita : citas) {
            switch (cita.getEstado()) {
                case PENDIENTE -> pendientes++;
                case EN_SALA_ESPERA -> enSalaEspera++;
                case EN_ATENCION -> enAtencion++;
                case COMPLETADA -> completadas++;
                case CANCELADA -> canceladas++;
                case NO_SHOW -> noShow++;
            }
        }

        return ResumenEstadosRecepcionDTO.builder()
                .total(citas.size())
                .pendientes(pendientes)
                .enSalaEspera(enSalaEspera)
                .enAtencion(enAtencion)
                .completadas(completadas)
                .canceladas(canceladas)
                .noShow(noShow)
                .build();
    }

    // Convierte una entidad Cita con sus relaciones cargadas en su DTO de respuesta para recepción.
    private CitaRecepcionResponseDTO mapearADTO(Cita cita) {
        Mascota mascota = cita.getMascota();
        Cliente cliente = mascota.getCliente();
        Servicio servicio = cita.getServicio();
        Personal veterinario = cita.getVeterinario();
        Consultorio consultorio = cita.getConsultorio();

        return CitaRecepcionResponseDTO.builder()
                .idCita(cita.getIdCita())
                .estado(cita.getEstado())
                .fechaHoraInicio(cita.getFechaHoraInicio())
                .fechaHoraFin(cita.getFechaHoraFin())
                .costoEstimado(cita.getCostoEstimado())
                .horaLlegada(cita.getHoraLlegada())
                .motivoCancelacion(cita.getMotivoCancelacion())
                .notas(cita.getNotas())
                .createdAt(cita.getCreatedAt())
                .idMascota(mascota.getIdMascota())
                .nombreMascota(mascota.getNombre())
                .especieMascota(mascota.getEspecie())
                .idCliente(cliente.getIdCliente())
                .nombreCliente(formatearNombreCompleto(cliente.getNombre(), cliente.getApellidos()))
                .telefonoCliente(cliente.getTelefono())
                .idServicio(servicio.getIdServicio())
                .nombreServicio(servicio.getNombre())
                .duracionMinutos(servicio.getDuracionMinutos())
                .idVeterinario(veterinario.getIdPersonal())
                .nombreVeterinario(formatearNombreCompleto(veterinario.getNombre(), veterinario.getApellidos()))
                .idConsultorio(consultorio != null ? consultorio.getIdConsultorio() : null)
                .nombreConsultorio(consultorio != null ? consultorio.getNombre() : null)
                .nombreTipoConsultorio(
                        consultorio != null && consultorio.getTipoConsultorio() != null
                                ? consultorio.getTipoConsultorio().getNombre()
                                : null
                )
                .build();
    }

    // Une nombre y apellidos limpiando espacios redundantes.
    private String formatearNombreCompleto(String nombre, String apellidos) {
        String n = (nombre != null) ? nombre.trim() : "";
        String a = (apellidos != null) ? apellidos.trim() : "";
        return (n + " " + a).trim();
    }
}
