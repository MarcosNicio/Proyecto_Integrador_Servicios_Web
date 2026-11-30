package com.veterinaria.notificaciones.service;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.caja.entity.OrdenCobro;
import com.veterinaria.caja.entity.Pago;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.notificaciones.dto.NotificacionResponseDTO;
import com.veterinaria.notificaciones.dto.ProgramarNotificacionRequestDTO;
import com.veterinaria.notificaciones.entity.CanalNotificacion;
import com.veterinaria.notificaciones.entity.EstadoNotificacion;
import com.veterinaria.notificaciones.entity.Notificacion;
import com.veterinaria.notificaciones.entity.TipoNotificacion;
import com.veterinaria.notificaciones.repository.NotificacionRepository;
import com.veterinaria.notificaciones.repository.VacunaProximaRow;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// Servicio principal de logica de negocio del modulo de notificaciones.
// Gestiona la emision multicanal (IN_APP + EMAIL) para los 4 eventos oficiales del sistema,
// la idempotencia de recordatorios programados, el despacho de cola PENDIENTE y las consultas por rol.
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificacionService {

    // Formato de fecha y hora legible incluido en los mensajes y firmas de deduplicacion de citas
    private static final DateTimeFormatter FORMATO_FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // Formato de fecha ISO utilizado en las alertas de proximas vacunas
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ISO_LOCAL_DATE;

    // Categorias validas aceptadas como filtro opcional en mis-notificaciones
    private static final Set<String> CATEGORIAS_VALIDAS = Set.of(
            NotificacionMapper.CATEGORIA_CITAS,
            NotificacionMapper.CATEGORIA_VACUNAS,
            NotificacionMapper.CATEGORIA_PAGOS
    );

    // Repositorio JPA de notificaciones con consultas por usuario, canal, estado e idempotencia
    private final NotificacionRepository notificacionRepository;

    // Repositorio JPA de usuarios para resolver destinatarios activos desde Cliente o JWT
    private final UsuarioRepository usuarioRepository;

    // Servicio encargado del envio de correos electronicos (SMTP real o modo simulado)
    private final EmailService emailService;

    // Mapper que enriquece las respuestas con titulo, categoria y ruta destino para el Frontend
    private final NotificacionMapper notificacionMapper;

    // Emite de inmediato la confirmacion de cita (CONFIRMACION_CITA) en canales IN_APP y EMAIL.
    // Si el cliente no cuenta con usuario web activo, omite silenciosamente sin afectar la transaccion de agenda.
    @Transactional
    public void notificarConfirmacionCita(Cita cita) {
        if (cita == null || cita.getMascota() == null) {
            return;
        }

        Optional<Usuario> usuarioOpt = resolverUsuarioActivoDeCliente(cita.getMascota().getCliente());
        if (usuarioOpt.isEmpty()) {
            log.debug("Se omite CONFIRMACION_CITA para cita #{}: el cliente no tiene usuario activo", cita.getIdCita());
            return;
        }

        Usuario usuario = usuarioOpt.get();
        String referencia = construirReferenciaCita(cita);
        String nombreConsultorio = cita.getConsultorio() != null
                ? cita.getConsultorio().getNombre()
                : "Por asignar en recepción";
        String nombreVeterinario = cita.getVeterinario() != null
                ? cita.getVeterinario().getNombre() + " " + cita.getVeterinario().getApellidos()
                : "Equipo médico";

        String mensaje = referencia
                + " Tu cita para " + cita.getMascota().getNombre()
                + " (" + cita.getServicio().getNombre() + ") con " + nombreVeterinario
                + " ha sido confirmada. Consultorio: " + nombreConsultorio + ".";

        emitirDualInAppYEmail(usuario, TipoNotificacion.CONFIRMACION_CITA, mensaje);
    }

    // Emite el recordatorio de 24 horas (RECORDATORIO_24H) de forma idempotente por cita y horario.
    // Retorna true si se genero al menos una notificacion nueva, o false si se omitio por duplicado o falta de usuario.
    @Transactional
    public boolean notificarRecordatorio24h(Cita cita) {
        if (cita == null || cita.getMascota() == null || cita.getFechaHoraInicio() == null) {
            return false;
        }

        Optional<Usuario> usuarioOpt = resolverUsuarioActivoDeCliente(cita.getMascota().getCliente());
        if (usuarioOpt.isEmpty()) {
            return false;
        }

        Usuario usuario = usuarioOpt.get();
        String referencia = construirReferenciaCita(cita);
        String nombreConsultorio = cita.getConsultorio() != null
                ? cita.getConsultorio().getNombre()
                : "Por asignar en recepción";

        String mensaje = referencia
                + " Recordatorio: la cita de " + cita.getMascota().getNombre()
                + " (" + cita.getServicio().getNombre() + ") es próximamente. Consultorio: " + nombreConsultorio + ".";

        return emitirDualIdempotente(usuario, TipoNotificacion.RECORDATORIO_24H, referencia, mensaje);
    }

    // Emite la alerta de vacuna o desparasitacion proxima/vencida (ALERTA_VACUNA) de forma idempotente.
    // Retorna true si se genero al menos una notificacion nueva, o false si ya fue notificada previamente.
    @Transactional
    public boolean notificarAlertaVacuna(VacunaProximaRow vacuna) {
        if (vacuna == null || vacuna.getIdUsuario() == null || vacuna.getFechaProximaDosis() == null) {
            return false;
        }

        Optional<Usuario> usuarioOpt = usuarioRepository.findById(vacuna.getIdUsuario())
                .filter(u -> Boolean.TRUE.equals(u.getActivo()));
        if (usuarioOpt.isEmpty()) {
            return false;
        }

        Usuario usuario = usuarioOpt.get();
        String biologico = vacuna.getNombreBiologico().trim();
        String fechaProximaTexto = vacuna.getFechaProximaDosis().format(FORMATO_FECHA);
        String referencia = "[" + formatearCodigoMascota(vacuna.getIdMascota())
                + " | " + biologico
                + " | Próx: " + fechaProximaTexto + "]";

        String etiquetaTipo = "DESPARASITACION".equalsIgnoreCase(vacuna.getTipo())
                ? "desparasitación"
                : "vacuna";
        boolean vencida = vacuna.getFechaProximaDosis().isBefore(LocalDate.now());
        String detalleEstado = vencida
                ? "venció el " + fechaProximaTexto
                : "está programada para el " + fechaProximaTexto;

        String mensaje = referencia
                + " La " + etiquetaTipo + " '" + biologico + "' de " + vacuna.getNombreMascota()
                + " " + detalleEstado + ". Agenda tu refuerzo desde el portal.";

        return emitirDualIdempotente(usuario, TipoNotificacion.ALERTA_VACUNA, referencia, mensaje);
    }

    // Emite de inmediato la notificacion de recibo de pago (RECIBO_PAGO) cuando una orden pasa a PAGADA.
    // Aplica tanto para cobros presenciales en mostrador como para pagos en linea del portal.
    @Transactional
    public void notificarReciboPago(OrdenCobro orden, List<Pago> pagos) {
        if (orden == null || orden.getCliente() == null) {
            return;
        }

        Optional<Usuario> usuarioOpt = resolverUsuarioActivoDeCliente(orden.getCliente());
        if (usuarioOpt.isEmpty()) {
            log.debug("Se omite RECIBO_PAGO para orden #{}: el cliente no tiene usuario activo", orden.getIdOrden());
            return;
        }

        Usuario usuario = usuarioOpt.get();
        String folioOrden = formatearFolioOrden(orden.getIdOrden());
        String totalTexto = orden.getTotal() != null
                ? orden.getTotal().setScale(2, RoundingMode.HALF_UP).toPlainString()
                : "0.00";
        String foliosRecibo = (pagos == null || pagos.isEmpty())
                ? "Sin folio"
                : pagos.stream().map(Pago::getFolioRecibo).collect(Collectors.joining(", "));

        String mensaje = "[" + folioOrden + "] Tu pago por $" + totalTexto
                + " MXN ha sido registrado correctamente. Folio(s) de recibo: " + foliosRecibo + ".";

        emitirDualInAppYEmail(usuario, TipoNotificacion.RECIBO_PAGO, mensaje);
    }

    // Crea una notificacion manual o programada solicitada por administracion.
    // Si fechaProgramada es futura, se guarda en cola PENDIENTE; en caso contrario, se despacha al instante.
    @Transactional
    public NotificacionResponseDTO programarNotificacion(ProgramarNotificacionRequestDTO dto) {
        Usuario usuario = usuarioRepository.findById(dto.getIdUsuario())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró el usuario con ID: " + dto.getIdUsuario()));

        if (!Boolean.TRUE.equals(usuario.getActivo())) {
            throw new BusinessException("No se puede notificar a un usuario inactivo");
        }

        String mensajeLimpio = dto.getMensaje() != null ? dto.getMensaje().trim() : "";
        if (mensajeLimpio.isEmpty()) {
            throw new BusinessException("El mensaje de la notificacion es obligatorio");
        }

        LocalDateTime ahora = LocalDateTime.now();
        Notificacion notificacion = Notificacion.builder()
                .usuario(usuario)
                .tipo(dto.getTipo())
                .canal(dto.getCanal())
                .mensaje(mensajeLimpio)
                .estado(EstadoNotificacion.PENDIENTE)
                .fechaProgramada(dto.getFechaProgramada())
                .fechaEnvio(null)
                .build();

        if (dto.getFechaProgramada() == null || !dto.getFechaProgramada().isAfter(ahora)) {
            despacharNotificacion(notificacion, ahora);
        }

        Notificacion guardada = notificacionRepository.saveAndFlush(notificacion);
        return notificacionMapper.mapearADTO(guardada);
    }

    // Procesa todas las notificaciones en cola PENDIENTE cuya fecha_programada ya fue alcanzada.
    // Retorna la cantidad total de registros procesados en este ciclo.
    @Transactional
    public int procesarColaPendientes() {
        LocalDateTime ahora = LocalDateTime.now();
        List<Notificacion> pendientes = notificacionRepository
                .findByEstadoAndFechaProgramadaLessThanEqualOrderByFechaProgramadaAscIdNotificacionAsc(
                        EstadoNotificacion.PENDIENTE,
                        ahora
                );

        int procesadas = 0;
        for (Notificacion notificacion : pendientes) {
            if (notificacion.getUsuario() == null || !Boolean.TRUE.equals(notificacion.getUsuario().getActivo())) {
                notificacion.setEstado(EstadoNotificacion.FALLIDA);
                notificacion.setFechaEnvio(null);
            } else {
                despacharNotificacion(notificacion, ahora);
            }
            notificacionRepository.saveAndFlush(notificacion);
            procesadas++;
        }

        return procesadas;
    }

    // Consulta las notificaciones visibles para el usuario autenticado en el portal web.
    // Filtra estrictamente canal = IN_APP y estado = ENVIADA para evitar duplicados con EMAIL o cola PENDIENTE.
    @Transactional(readOnly = true)
    public List<NotificacionResponseDTO> listarMisNotificaciones(
            TipoNotificacion tipo,
            String categoria,
            Authentication auth) {
        Usuario usuario = resolverUsuarioAutenticado(auth);
        String categoriaNormalizada = normalizarYValidarCategoria(categoria);

        return notificacionRepository
                .findByUsuarioIdUsuarioAndCanalAndEstadoOrderByFechaEnvioDescIdNotificacionDesc(
                        usuario.getIdUsuario(),
                        CanalNotificacion.IN_APP,
                        EstadoNotificacion.ENVIADA
                )
                .stream()
                .filter(n -> tipo == null || n.getTipo() == tipo)
                .filter(n -> categoriaNormalizada == null
                        || categoriaNormalizada.equals(notificacionMapper.resolverCategoria(n.getTipo())))
                .map(notificacionMapper::mapearADTO)
                .toList();
    }

    // Consulta administrativa de la bitacora completa de notificaciones con filtros opcionales combinables.
    @Transactional(readOnly = true)
    public List<NotificacionResponseDTO> listarTodas(
            Integer idUsuario,
            TipoNotificacion tipo,
            CanalNotificacion canal,
            EstadoNotificacion estado) {
        List<Notificacion> base = idUsuario != null
                ? notificacionRepository.findByUsuarioIdUsuarioOrderByIdNotificacionDesc(idUsuario)
                : notificacionRepository.findAllByOrderByIdNotificacionDesc();

        return base.stream()
                .filter(n -> tipo == null || n.getTipo() == tipo)
                .filter(n -> canal == null || n.getCanal() == canal)
                .filter(n -> estado == null || n.getEstado() == estado)
                .map(notificacionMapper::mapearADTO)
                .toList();
    }

    // METODOS AUXILIARES PRIVADOS

    // Emite de forma inmediata un aviso en canal IN_APP (visible en portal) y en canal EMAIL.
    private void emitirDualInAppYEmail(Usuario usuario, TipoNotificacion tipo, String mensaje) {
        LocalDateTime ahora = LocalDateTime.now();
        guardarYDespacharCanal(usuario, tipo, CanalNotificacion.IN_APP, mensaje, ahora);
        guardarYDespacharCanal(usuario, tipo, CanalNotificacion.EMAIL, mensaje, ahora);
    }

    // Emite en canales IN_APP y EMAIL verificando antes que no exista un envio previo no fallido con la misma referencia.
    private boolean emitirDualIdempotente(Usuario usuario, TipoNotificacion tipo, String referencia, String mensaje) {
        LocalDateTime ahora = LocalDateTime.now();
        boolean generada = false;

        if (!yaExisteNotificacionActiva(usuario.getIdUsuario(), tipo, CanalNotificacion.IN_APP, referencia)) {
            guardarYDespacharCanal(usuario, tipo, CanalNotificacion.IN_APP, mensaje, ahora);
            generada = true;
        }

        if (!yaExisteNotificacionActiva(usuario.getIdUsuario(), tipo, CanalNotificacion.EMAIL, referencia)) {
            guardarYDespacharCanal(usuario, tipo, CanalNotificacion.EMAIL, mensaje, ahora);
            generada = true;
        }

        return generada;
    }

    // Comprueba si ya se emitio o encolo una notificacion no fallida para ese usuario, tipo, canal y referencia.
    private boolean yaExisteNotificacionActiva(
            Integer idUsuario,
            TipoNotificacion tipo,
            CanalNotificacion canal,
            String referencia) {
        return notificacionRepository.existsByUsuarioIdUsuarioAndTipoAndCanalAndMensajeContainingAndEstadoNot(
                idUsuario,
                tipo,
                canal,
                referencia,
                EstadoNotificacion.FALLIDA
        );
    }

    // Construye, despacha y persiste una notificacion para un canal especifico.
    private void guardarYDespacharCanal(
            Usuario usuario,
            TipoNotificacion tipo,
            CanalNotificacion canal,
            String mensaje,
            LocalDateTime ahora) {
        Notificacion notificacion = Notificacion.builder()
                .usuario(usuario)
                .tipo(tipo)
                .canal(canal)
                .mensaje(mensaje)
                .estado(EstadoNotificacion.PENDIENTE)
                .fechaProgramada(null)
                .fechaEnvio(null)
                .build();

        despacharNotificacion(notificacion, ahora);
        notificacionRepository.saveAndFlush(notificacion);
    }

    // Ejecuta la logica de entrega segun el canal y actualiza el estado (ENVIADA o FALLIDA) y fechaEnvio.
    private void despacharNotificacion(Notificacion notificacion, LocalDateTime ahora) {
        if (notificacion.getCanal() == CanalNotificacion.EMAIL) {
            boolean enviado = emailService.enviarCorreo(
                    notificacion.getUsuario().getCorreo(),
                    notificacion.getTipo(),
                    notificacion.getMensaje()
            );
            if (enviado) {
                notificacion.setEstado(EstadoNotificacion.ENVIADA);
                notificacion.setFechaEnvio(ahora);
            } else {
                notificacion.setEstado(EstadoNotificacion.FALLIDA);
                notificacion.setFechaEnvio(null);
            }
            return;
        }

        if (notificacion.getCanal() == CanalNotificacion.PUSH || notificacion.getCanal() == CanalNotificacion.WHATSAPP) {
            log.info("[CANAL {} SIMULADO] Usuario: {} | Tipo: {} | Mensaje: {}",
                    notificacion.getCanal(),
                    notificacion.getUsuario().getCorreo(),
                    notificacion.getTipo(),
                    notificacion.getMensaje());
        }

        notificacion.setEstado(EstadoNotificacion.ENVIADA);
        notificacion.setFechaEnvio(ahora);
    }

    // Obtiene el Usuario activo vinculado a un Cliente; retorna vacio si el cliente no tiene cuenta web o esta inactivo.
    private Optional<Usuario> resolverUsuarioActivoDeCliente(Cliente cliente) {
        if (cliente == null || cliente.getIdUsuario() == null) {
            return Optional.empty();
        }
        return usuarioRepository.findById(cliente.getIdUsuario())
                .filter(u -> Boolean.TRUE.equals(u.getActivo()));
    }

    // Resuelve el usuario autenticado a partir del correo contenido en el token JWT.
    private Usuario resolverUsuarioAutenticado(Authentication auth) {
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new BusinessException("No se pudo identificar al usuario autenticado");
        }
        return usuarioRepository.findByCorreo(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró el usuario autenticado: " + auth.getName()));
    }

    // Normaliza y valida el filtro opcional de categoria (CITAS, VACUNAS o PAGOS).
    private String normalizarYValidarCategoria(String categoria) {
        if (categoria == null || categoria.isBlank()) {
            return null;
        }
        String normalizada = categoria.trim().toUpperCase(Locale.ROOT);
        if (!CATEGORIAS_VALIDAS.contains(normalizada)) {
            throw new BusinessException("Categoría de notificación inválida: " + categoria
                    + ". Valores permitidos: CITAS, VACUNAS, PAGOS");
        }
        return normalizada;
    }

    // Construye la firma legible y deterministica de una cita para mensaje e idempotencia.
    private String construirReferenciaCita(Cita cita) {
        return "[" + formatearFolioCita(cita.getIdCita())
                + " | " + cita.getFechaHoraInicio().format(FORMATO_FECHA_HORA) + "]";
    }

    // Formatea el identificador de cita con el prefijo visual estandar CIT-XXXX.
    private String formatearFolioCita(Integer idCita) {
        return String.format("CIT-%04d", idCita != null ? idCita : 0);
    }

    // Formatea el identificador de mascota con el prefijo visual estandar PAC-XXXX.
    private String formatearCodigoMascota(Integer idMascota) {
        return String.format("PAC-%04d", idMascota != null ? idMascota : 0);
    }

    // Formatea el identificador de orden de cobro con el prefijo visual estandar ORD-XXXX.
    private String formatearFolioOrden(Integer idOrden) {
        return String.format("ORD-%04d", idOrden != null ? idOrden : 0);
    }
}
