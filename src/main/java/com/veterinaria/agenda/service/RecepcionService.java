package com.veterinaria.agenda.service;

import com.veterinaria.agenda.dto.ActualizarNotasCitaRequestDTO;
import com.veterinaria.agenda.dto.AsignarConsultorioRequestDTO;
import com.veterinaria.agenda.dto.CancelarCitaRequestDTO;
import com.veterinaria.agenda.dto.CitaRecepcionResponseDTO;
import com.veterinaria.agenda.dto.IniciarAtencionRequestDTO;
import com.veterinaria.agenda.dto.ResumenEstadosRecepcionDTO;
import com.veterinaria.agenda.dto.TableroRecepcionResponseDTO;
import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.Consultorio;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.agenda.repository.ConsultorioRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ConflictException;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

// Servicio de lógica de negocio para el módulo de recepción (gestión diaria y sala de espera).
// Encapsula las consultas del tablero diario, sala de espera ordenada por llegada, listados filtrados,
// detalle con control de pertenencia por rol y la máquina de estados operativa sobre CITAS.
@Service
@RequiredArgsConstructor
public class RecepcionService {

    // Mensaje estándar cuando un cliente intenta consultar o cancelar una cita de otro cliente
    public static final String MENSAJE_SIN_PERMISO_CITA = "No tienes permiso para acceder a las citas de otro cliente";

    // Estados que liberan el horario del consultorio y del veterinario
    private static final Set<EstadoCita> ESTADOS_LIBERAN_HORARIO =
            EnumSet.of(EstadoCita.CANCELADA, EstadoCita.NO_SHOW);

    // Estados finales que ya no admiten cambios de estado, consultorio ni notas en recepción
    private static final Set<EstadoCita> ESTADOS_TERMINALES =
            EnumSet.of(EstadoCita.COMPLETADA, EstadoCita.CANCELADA, EstadoCita.NO_SHOW);

    // Repositorio JPA de citas con consultas derivadas, EntityGraph y bloqueo pesimista
    private final CitaRepository citaRepository;

    // Repositorio JPA de consultorios para validar disponibilidad y compatibilidad de tipo
    private final ConsultorioRepository consultorioRepository;

    // Repositorio JPA de usuarios para resolver el perfil autenticado desde el token JWT
    private final UsuarioRepository usuarioRepository;

    // Repositorio JPA de clientes para resolver el perfil cuando consulta un rol CLIENTE
    private final ClienteRepository clienteRepository;

    // Repositorio JPA de personal para resolver el perfil cuando consulta o atiende un rol VETERINARIO
    private final PersonalRepository personalRepository;

    // MÉTODOS PÚBLICOS DE CONSULTA - TABLERO, SALA DE ESPERA Y LISTADOS DE RECEPCIÓN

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
            validarPertenenciaCliente(cita, usuario);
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
            Personal veterinario = obtenerPerfilPersonalOError(usuario);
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

    // MÉTODOS PÚBLICOS DE GESTIÓN - MÁQUINA DE ESTADOS, CONSULTORIO Y NOTAS

    // Registra la llegada del cliente y su mascota a recepción (check-in).
    // Transición permitida: PENDIENTE -> EN_SALA_ESPERA, registrando horaLlegada = ahora.
    @Transactional
    public CitaRecepcionResponseDTO marcarLlegada(Integer idCita) {
        Cita cita = buscarCitaConBloqueoOError(idCita);

        if (cita.getEstado() != EstadoCita.PENDIENTE) {
            throw new ConflictException(
                    "Solo se puede marcar llegada de una cita en estado PENDIENTE (estado actual: " + cita.getEstado() + ")"
            );
        }

        cita.setEstado(EstadoCita.EN_SALA_ESPERA);
        cita.setHoraLlegada(LocalDateTime.now());

        Cita citaActualizada = citaRepository.save(cita);
        return mapearADTO(citaActualizada);
    }

    // Pasa un paciente de sala de espera a consultorio para iniciar la atención clínica.
    // Transición permitida: EN_SALA_ESPERA -> EN_ATENCION.
    // Permite asignar o confirmar un consultorio en el mismo paso, validando exclusividad
    // del veterinario y del consultorio en estado EN_ATENCION.
    @Transactional
    public CitaRecepcionResponseDTO iniciarAtencion(
            Integer idCita,
            IniciarAtencionRequestDTO dto,
            Authentication authentication) {
        Cita cita = buscarCitaConBloqueoOError(idCita);

        Usuario usuario = obtenerUsuarioAutenticado(authentication);
        if (usuario.getRol() == Rol.VETERINARIO) {
            validarPertenenciaVeterinario(cita, usuario, "Solo puedes iniciar atención de tus propias citas asignadas");
        }

        if (cita.getEstado() != EstadoCita.EN_SALA_ESPERA) {
            throw new ConflictException(
                    "Solo se puede iniciar atención de una cita en estado EN_SALA_ESPERA (estado actual: " + cita.getEstado() + ")"
            );
        }

        // Si se envía consultorio en la petición, se valida y asigna dentro de la misma transacción
        if (dto != null && dto.getIdConsultorio() != null) {
            Consultorio consultorio = validarYResolverConsultorioParaCita(cita, dto.getIdConsultorio());
            cita.setConsultorio(consultorio);
        }

        // Si el servicio requiere un tipo de consultorio específico, no puede iniciar sin consultorio asignado
        if (cita.getServicio().getIdTipoConsultorio() != null && cita.getConsultorio() == null) {
            throw new BusinessException("Este servicio requiere asignar un consultorio antes de iniciar la atención");
        }

        // Un veterinario no puede tener dos pacientes simultáneamente en estado EN_ATENCION
        if (citaRepository.existsByVeterinarioIdPersonalAndEstadoAndIdCitaNot(
                cita.getVeterinario().getIdPersonal(), EstadoCita.EN_ATENCION, cita.getIdCita())) {
            throw new ConflictException("El veterinario ya tiene otra cita actualmente en atención");
        }

        // Un consultorio no puede tener dos pacientes simultáneamente en estado EN_ATENCION
        if (cita.getConsultorio() != null
                && citaRepository.existsByConsultorioIdConsultorioAndEstadoAndIdCitaNot(
                        cita.getConsultorio().getIdConsultorio(), EstadoCita.EN_ATENCION, cita.getIdCita())) {
            throw new ConflictException(
                    "El consultorio '" + cita.getConsultorio().getNombre() + "' ya tiene otra cita actualmente en atención"
            );
        }

        cita.setEstado(EstadoCita.EN_ATENCION);

        Cita citaActualizada = citaRepository.save(cita);
        return mapearADTO(citaActualizada);
    }

    // Marca una cita como NO_SHOW cuando el cliente no se presentó, liberando el horario.
    // Transición permitida: PENDIENTE -> NO_SHOW, únicamente si ya pasó la hora programada de inicio.
    @Transactional
    public CitaRecepcionResponseDTO marcarNoShow(Integer idCita) {
        Cita cita = buscarCitaConBloqueoOError(idCita);

        if (cita.getEstado() != EstadoCita.PENDIENTE) {
            throw new ConflictException(
                    "Solo se puede marcar como NO_SHOW una cita en estado PENDIENTE (estado actual: " + cita.getEstado() + ")"
            );
        }

        if (cita.getFechaHoraInicio().isAfter(LocalDateTime.now())) {
            throw new BusinessException(
                    "No se puede marcar como NO_SHOW antes de la hora programada de inicio de la cita"
            );
        }

        cita.setEstado(EstadoCita.NO_SHOW);

        Cita citaActualizada = citaRepository.save(cita);
        return mapearADTO(citaActualizada);
    }

    // Cancela una cita registrando obligatoriamente el motivo en motivo_cancelacion y liberando el horario.
    // - ADMIN / CAJERO: pueden cancelar citas en PENDIENTE o EN_SALA_ESPERA.
    // - CLIENTE: solo puede cancelar citas propias que sigan en estado PENDIENTE.
    @Transactional
    public CitaRecepcionResponseDTO cancelarCita(
            Integer idCita,
            CancelarCitaRequestDTO dto,
            Authentication authentication) {
        String motivoNormalizado = validarYNormalizarMotivoCancelacion(dto);
        Cita cita = buscarCitaConBloqueoOError(idCita);
        Usuario usuario = obtenerUsuarioAutenticado(authentication);

        if (usuario.getRol() == Rol.CLIENTE) {
            validarPertenenciaCliente(cita, usuario);
            if (cita.getEstado() != EstadoCita.PENDIENTE) {
                throw new ConflictException(
                        "Como cliente solo puedes cancelar citas en estado PENDIENTE (estado actual: " + cita.getEstado() + ")"
                );
            }
        } else if (usuario.getRol() == Rol.ADMIN || usuario.getRol() == Rol.CAJERO) {
            if (cita.getEstado() != EstadoCita.PENDIENTE && cita.getEstado() != EstadoCita.EN_SALA_ESPERA) {
                throw new ConflictException("No se puede cancelar una cita en estado " + cita.getEstado());
            }
        } else {
            throw new ForbiddenException("No tienes permiso para cancelar citas");
        }

        cita.setEstado(EstadoCita.CANCELADA);
        cita.setMotivoCancelacion(motivoNormalizado);

        Cita citaActualizada = citaRepository.save(cita);
        return mapearADTO(citaActualizada);
    }

    // Asigna o cambia el consultorio físico de una cita no terminal (PENDIENTE, EN_SALA_ESPERA o EN_ATENCION).
    // Valida que el consultorio exista, esté activo, coincida con el tipo requerido por el servicio,
    // no presente traslape horario y (si la cita ya está EN_ATENCION) no tenga otro paciente atendiéndose.
    @Transactional
    public CitaRecepcionResponseDTO asignarConsultorio(Integer idCita, AsignarConsultorioRequestDTO dto) {
        if (dto == null || dto.getIdConsultorio() == null) {
            throw new BusinessException("El ID del consultorio es obligatorio");
        }

        Cita cita = buscarCitaConBloqueoOError(idCita);
        if (ESTADOS_TERMINALES.contains(cita.getEstado())) {
            throw new ConflictException(
                    "No se puede cambiar el consultorio de una cita en estado " + cita.getEstado()
            );
        }

        Consultorio consultorio = validarYResolverConsultorioParaCita(cita, dto.getIdConsultorio());

        if (cita.getEstado() == EstadoCita.EN_ATENCION
                && citaRepository.existsByConsultorioIdConsultorioAndEstadoAndIdCitaNot(
                        consultorio.getIdConsultorio(), EstadoCita.EN_ATENCION, cita.getIdCita())) {
            throw new ConflictException(
                    "El consultorio '" + consultorio.getNombre() + "' ya tiene otra cita actualmente en atención"
            );
        }

        cita.setConsultorio(consultorio);

        Cita citaActualizada = citaRepository.save(cita);
        return mapearADTO(citaActualizada);
    }

    // Actualiza las notas operativas de una cita no terminal (PENDIENTE, EN_SALA_ESPERA o EN_ATENCION).
    // Si el usuario es VETERINARIO, solo puede editar las notas de sus propias citas asignadas.
    @Transactional
    public CitaRecepcionResponseDTO actualizarNotas(
            Integer idCita,
            ActualizarNotasCitaRequestDTO dto,
            Authentication authentication) {
        Cita cita = buscarCitaConBloqueoOError(idCita);
        if (ESTADOS_TERMINALES.contains(cita.getEstado())) {
            throw new ConflictException(
                    "No se pueden modificar las notas de una cita en estado " + cita.getEstado()
            );
        }

        Usuario usuario = obtenerUsuarioAutenticado(authentication);
        if (usuario.getRol() == Rol.VETERINARIO) {
            validarPertenenciaVeterinario(cita, usuario, "Solo puedes actualizar las notas de tus propias citas asignadas");
        } else if (usuario.getRol() != Rol.ADMIN && usuario.getRol() != Rol.CAJERO) {
            throw new ForbiddenException("No tienes permiso para actualizar las notas operativas de una cita");
        }

        String notasNormalizadas = (dto != null && dto.getNotas() != null && !dto.getNotas().trim().isEmpty())
                ? dto.getNotas().trim()
                : null;
        if (notasNormalizadas != null && notasNormalizadas.length() > 2000) {
            throw new BusinessException("Las notas no pueden exceder los 2000 caracteres");
        }

        cita.setNotas(notasNormalizadas);

        Cita citaActualizada = citaRepository.save(cita);
        return mapearADTO(citaActualizada);
    }

    // MÉTODOS AUXILIARES INTERNOS

    // Busca una cita aplicando bloqueo pesimista FOR UPDATE o lanza 404 si no existe.
    private Cita buscarCitaConBloqueoOError(Integer idCita) {
        return citaRepository.findWithLockByIdCita(idCita)
                .orElseThrow(() -> new ResourceNotFoundException("Cita no encontrada con ID: " + idCita));
    }

    // Valida existencia, estado activo, compatibilidad de tipo y ausencia de traslapes del consultorio.
    private Consultorio validarYResolverConsultorioParaCita(Cita cita, Integer idConsultorio) {
        Consultorio consultorio = consultorioRepository.findById(idConsultorio)
                .orElseThrow(() -> new ResourceNotFoundException("Consultorio no encontrado con ID: " + idConsultorio));

        if (!Boolean.TRUE.equals(consultorio.getActivo())) {
            throw new BusinessException(
                    "El consultorio '" + consultorio.getNombre() + "' está desactivado y no puede asignarse a citas"
            );
        }

        Integer idTipoRequerido = cita.getServicio().getIdTipoConsultorio();
        if (idTipoRequerido != null
                && !Objects.equals(consultorio.getTipoConsultorio().getIdTipoConsultorio(), idTipoRequerido)) {
            throw new BusinessException(
                    "El consultorio '" + consultorio.getNombre()
                            + "' no corresponde al tipo de consultorio requerido por el servicio '"
                            + cita.getServicio().getNombre() + "'"
            );
        }

        boolean existeTraslape = citaRepository
                .existsByConsultorioIdConsultorioAndEstadoNotInAndIdCitaNotAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                        consultorio.getIdConsultorio(),
                        ESTADOS_LIBERAN_HORARIO,
                        cita.getIdCita(),
                        cita.getFechaHoraFin(),
                        cita.getFechaHoraInicio()
                );
        if (existeTraslape) {
            throw new ConflictException(
                    "El consultorio '" + consultorio.getNombre() + "' ya tiene otra cita programada en ese horario"
            );
        }

        return consultorio;
    }

    // Valida que el motivo de cancelación no sea nulo ni vacío y respete la longitud máxima de 255 caracteres.
    private String validarYNormalizarMotivoCancelacion(CancelarCitaRequestDTO dto) {
        if (dto == null || dto.getMotivo() == null || dto.getMotivo().trim().isEmpty()) {
            throw new BusinessException("El motivo de cancelación es obligatorio");
        }
        String motivoLimpio = dto.getMotivo().trim();
        if (motivoLimpio.length() > 255) {
            throw new BusinessException("El motivo de cancelación no puede exceder los 255 caracteres");
        }
        return motivoLimpio;
    }

    // Verifica que la mascota de la cita pertenezca al usuario CLIENTE autenticado.
    private void validarPertenenciaCliente(Cita cita, Usuario usuario) {
        Integer idUsuarioPropietario = cita.getMascota().getCliente().getIdUsuario();
        if (!Objects.equals(idUsuarioPropietario, usuario.getIdUsuario())) {
            throw new ForbiddenException(MENSAJE_SIN_PERMISO_CITA);
        }
    }

    // Verifica que la cita esté asignada al perfil de personal del VETERINARIO autenticado.
    private void validarPertenenciaVeterinario(Cita cita, Usuario usuario, String mensajeError) {
        Personal veterinario = obtenerPerfilPersonalOError(usuario);
        if (!Objects.equals(cita.getVeterinario().getIdPersonal(), veterinario.getIdPersonal())) {
            throw new ForbiddenException(mensajeError);
        }
    }

    // Obtiene el perfil de personal vinculado al usuario autenticado o lanza 404 si no existe.
    private Personal obtenerPerfilPersonalOError(Usuario usuario) {
        return personalRepository.findByUsuarioIdUsuario(usuario.getIdUsuario())
                .orElseThrow(() -> new ResourceNotFoundException("Tu cuenta no tiene un perfil de personal asociado"));
    }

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
