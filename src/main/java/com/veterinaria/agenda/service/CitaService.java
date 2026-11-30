package com.veterinaria.agenda.service;

import com.veterinaria.agenda.dto.CitaRecepcionResponseDTO;
import com.veterinaria.agenda.dto.CitaRequestDTO;
import com.veterinaria.agenda.dto.ReagendarCitaRequestDTO;
import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.Consultorio;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.clientes.service.ValidadorAccesoCliente;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ConflictException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.notificaciones.service.NotificacionService;
import com.veterinaria.personal.entity.Personal;
import com.veterinaria.personal.repository.PersonalRepository;
import com.veterinaria.servicios.entity.Servicio;
import com.veterinaria.servicios.service.ServicioService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Agendado de citas: valida los datos, comprueba que el horario sigue libre, asigna el consultorio,
 * calcula el costo estimado y guarda la cita en estado {@code PENDIENTE}.
 * <p>
 * Para que dos personas no tomen el mismo horario a la vez, la transacción bloquea la fila del
 * veterinario (y los consultorios del tipo) antes de volver a comprobar la disponibilidad: la segunda
 * petición espera, ve la cita de la primera y recibe 409.
 */
@Service
@RequiredArgsConstructor
public class CitaService {

    private final CitaRepository citaRepository;
    private final MascotaRepository mascotaRepository;
    private final PersonalRepository personalRepository;
    private final DisponibilidadService disponibilidadService;
    private final ServicioService servicioService;
    private final ValidadorAccesoCliente validadorAccesoCliente;
    private final RecepcionService recepcionService;
    // Servicio de notificaciones para emitir CONFIRMACION_CITA al agendar o reagendar
    private final NotificacionService notificacionService;

    /**
     * Agenda una cita. Si quien llama es CLIENTE, la mascota debe ser suya; ADMIN y CAJERO agendan
     * para cualquier cliente.
     */
    @Transactional
    public CitaRecepcionResponseDTO agendar(CitaRequestDTO dto, Authentication authentication) {
        LocalDateTime inicio = dto.getFechaHoraInicio();
        if (inicio.getSecond() != 0 || inicio.getNano() != 0) {
            throw new BusinessException("La hora de inicio debe ser en minutos exactos (sin segundos)");
        }
        if (!inicio.isAfter(LocalDateTime.now())) {
            throw new BusinessException("No se puede agendar una cita en una fecha y hora pasadas");
        }

        Mascota mascota = mascotaRepository.findById(dto.getIdMascota())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la mascota con ID: " + dto.getIdMascota()));
        validadorAccesoCliente.validarAccesoAMascota(mascota);
        if (!Boolean.TRUE.equals(mascota.getActivo())) {
            throw new BusinessException("La mascota está dada de baja");
        }

        Servicio servicio = disponibilidadService.obtenerServicioActivo(dto.getIdServicio());
        disponibilidadService.obtenerVeterinarioActivo(dto.getIdVeterinario());

        // Se atiende de una en una las citas de este veterinario
        Personal veterinario = personalRepository.findByIdParaReservar(dto.getIdVeterinario())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró el veterinario con ID: " + dto.getIdVeterinario()));

        LocalDateTime fin = inicio.plusMinutes(servicio.getDuracionMinutos());
        Consultorio consultorio = disponibilidadService
                .comprobarHorarioYElegirConsultorio(veterinario, servicio, inicio, fin);

        Cita cita = citaRepository.saveAndFlush(Cita.builder()
                .mascota(mascota)
                .servicio(servicio)
                .veterinario(veterinario)
                .consultorio(consultorio)
                .fechaHoraInicio(inicio)
                .fechaHoraFin(fin)
                .costoEstimado(cotizar(servicio, mascota))
                .estado(EstadoCita.PENDIENTE)
                .notas(limpiar(dto.getNotas()))
                .build());

        // Emite automaticamente la confirmacion de cita en canales IN_APP y EMAIL si el cliente tiene usuario activo
        notificacionService.notificarConfirmacionCita(cita);

        return recepcionService.obtenerDetallePorId(cita.getIdCita(), authentication);
    }

    /**
     * Mueve una cita {@code PENDIENTE} a otro horario y, si se indica, a otro veterinario. El servicio, la
     * mascota y el costo no cambian. Si quien llama es CLIENTE, la cita debe ser de una mascota suya.
     * <p>
     * La cita en sí no cuenta como ocupación (se puede mover unos minutos dentro de su propio horario) y
     * conserva su consultorio si sigue libre. Usa los mismos bloqueos que {@link #agendar}.
     */
    @Transactional
    public CitaRecepcionResponseDTO reagendar(Integer idCita, ReagendarCitaRequestDTO dto, Authentication authentication) {
        LocalDateTime inicio = dto.getFechaHoraInicio();
        if (inicio.getSecond() != 0 || inicio.getNano() != 0) {
            throw new BusinessException("La hora de inicio debe ser en minutos exactos (sin segundos)");
        }
        if (!inicio.isAfter(LocalDateTime.now())) {
            throw new BusinessException("No se puede reagendar una cita a una fecha y hora pasadas");
        }

        Cita cita = citaRepository.findWithLockByIdCita(idCita)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la cita con ID: " + idCita));
        validadorAccesoCliente.validarAccesoAMascota(cita.getMascota());
        if (cita.getEstado() != EstadoCita.PENDIENTE) {
            throw new ConflictException("Solo se puede reagendar una cita pendiente; esta está en estado " + cita.getEstado());
        }

        Integer idVeterinario = dto.getIdVeterinario() != null
                ? dto.getIdVeterinario() : cita.getVeterinario().getIdPersonal();
        disponibilidadService.obtenerVeterinarioActivo(idVeterinario);
        Personal veterinario = personalRepository.findByIdParaReservar(idVeterinario)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el veterinario con ID: " + idVeterinario));

        Servicio servicio = cita.getServicio();
        LocalDateTime fin = inicio.plusMinutes(servicio.getDuracionMinutos());
        Integer idConsultorioActual = cita.getConsultorio() != null ? cita.getConsultorio().getIdConsultorio() : null;
        Consultorio consultorio = disponibilidadService.comprobarHorarioYElegirConsultorio(
                veterinario, servicio, inicio, fin, cita.getIdCita(), idConsultorioActual);

        cita.setVeterinario(veterinario);
        cita.setConsultorio(consultorio);
        cita.setFechaHoraInicio(inicio);
        cita.setFechaHoraFin(fin);
        citaRepository.saveAndFlush(cita);

        // Emite confirmacion del nuevo horario reagendado al propietario de la mascota
        notificacionService.notificarConfirmacionCita(cita);

        return recepcionService.obtenerDetallePorId(cita.getIdCita(), authentication);
    }

    /** Costo con la tarifa de la especie y el peso de la mascota; sin peso registrado, el precio base. */
    private BigDecimal cotizar(Servicio servicio, Mascota mascota) {
        BigDecimal peso = mascota.getPesoActualKg();
        if (peso == null || peso.compareTo(BigDecimal.ZERO) <= 0) {
            return servicio.getPrecioBase();
        }
        return servicioService.calcularPrecio(servicio.getIdServicio(), mascota.getEspecie(), peso).getPrecioFinal();
    }

    private String limpiar(String notas) {
        if (notas == null || notas.isBlank()) {
            return null;
        }
        return notas.trim();
    }
}
