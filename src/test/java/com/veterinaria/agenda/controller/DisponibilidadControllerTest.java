package com.veterinaria.agenda.controller;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.Consultorio;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.entity.HorarioClinica;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.agenda.repository.ConsultorioRepository;
import com.veterinaria.agenda.repository.HorarioClinicaRepository;
import com.veterinaria.agenda.repository.TipoConsultorioRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.personal.entity.BloqueoDisponibilidad;
import com.veterinaria.personal.entity.HorarioPersonal;
import com.veterinaria.personal.entity.MotivoBloqueo;
import com.veterinaria.personal.entity.Personal;
import com.veterinaria.personal.repository.BloqueoDisponibilidadRepository;
import com.veterinaria.personal.repository.HorarioPersonalRepository;
import com.veterinaria.personal.repository.PersonalRepository;
import com.veterinaria.servicios.entity.CategoriaServicio;
import com.veterinaria.servicios.entity.Servicio;
import com.veterinaria.servicios.repository.CategoriaServicioRepository;
import com.veterinaria.servicios.repository.ServicioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integración de GET /api/agenda/disponibilidad contra PostgreSQL real.
// Cubre el cruce de horario de clínica, turno del veterinario, bloqueos, citas activas, consultorios
// del tipo del servicio, estados que liberan el horario, validaciones y acceso por sesión.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DisponibilidadControllerTest {

    private static final String URL = "/api/agenda/disponibilidad";
    // Fecha futura lejana: se busca el próximo martes para tener un día de semana conocido (dia_semana = 2)
    private static final LocalDate MARTES = LocalDate.of(2031, 6, 10);
    private static final int DIA_MARTES = 2;
    private static final String CORREO_CLIENTE = "cliente.disp.test@correo.com";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private HorarioPersonalRepository horarioPersonalRepository;
    @Autowired private BloqueoDisponibilidadRepository bloqueoRepository;
    @Autowired private HorarioClinicaRepository horarioClinicaRepository;
    @Autowired private ConsultorioRepository consultorioRepository;
    @Autowired private TipoConsultorioRepository tipoConsultorioRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;
    @Autowired private CitaRepository citaRepository;

    private Personal vet;
    private Personal otroVet;
    private Servicio servicio30;
    private Mascota mascota;
    private Consultorio consultorio1;
    private Consultorio consultorio2;

    @BeforeEach
    void preparar() {
        vet = guardarPersonal("vet.disp.test@veterinaria.com", Rol.VETERINARIO, "CED-D1");
        otroVet = guardarPersonal("otrovet.disp.test@veterinaria.com", Rol.VETERINARIO, "CED-D2");

        Usuario usuarioCliente = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(CORREO_CLIENTE).passwordHash("$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000")
                .rol(Rol.CLIENTE).build());
        Cliente cliente = clienteRepository.saveAndFlush(Cliente.builder()
                .idUsuario(usuarioCliente.getIdUsuario()).nombre("Ana").apellidos("Disp").telefono("5551000099").build());
        mascota = mascotaRepository.saveAndFlush(Mascota.builder()
                .cliente(cliente).nombre("Firu").especie("Perro").sexo(SexoMascota.MACHO).activo(true).build());

        Integer idTipoConsulta = tipoConsultorioRepository.findByNombreIgnoreCase("Consulta").orElseThrow().getIdTipoConsultorio();
        consultorio1 = consultorioRepository.findByNombreIgnoreCase("Consultorio 1").orElseThrow();
        consultorio2 = consultorioRepository.findByNombreIgnoreCase("Consultorio 2").orElseThrow();
        servicio30 = guardarServicio("Consulta Disp Test", idTipoConsulta, 30, true);
    }

    @Test
    void sinOcupacionesDevuelveHorariosCadaDuracionDelServicio() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 11, 0);

        consultar(vet, servicio30, MARTES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duracionMinutos").value(30))
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00", "09:30", "10:00", "10:30")))
                .andExpect(jsonPath("$.slots[0].horaFin").value("09:30"))
                .andExpect(jsonPath("$.motivoSinHorarios").value(nullValue()));
    }

    @Test
    void elTurnoSeRecortaAlHorarioDeLaClinica() throws Exception {
        // La clínica abre a las 08:00 los martes: el turno 06:00-09:00 solo aporta 08:00-09:00
        turno(vet, DIA_MARTES, 6, 0, 9, 0);

        consultar(vet, servicio30, MARTES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("08:00", "08:30")));
    }

    @Test
    void variosTurnosEnElDiaSeSumanYElHuecoEntreTurnosNoSeOfrece() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 10, 0);
        turno(vet, DIA_MARTES, 16, 0, 17, 0);

        consultar(vet, servicio30, MARTES)
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00", "09:30", "16:00", "16:30")));
    }

    @Test
    void unaCitaActivaDelVeterinarioOcupaSuHorario() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 11, 0);
        cita(vet, consultorio1, MARTES.atTime(9, 30), 30, EstadoCita.PENDIENTE);

        consultar(vet, servicio30, MARTES)
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00", "10:00", "10:30")));
    }

    @Test
    void citasCanceladasYNoShowLiberanElHorario() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 10, 0);
        cita(vet, consultorio1, MARTES.atTime(9, 0), 30, EstadoCita.CANCELADA);
        cita(vet, consultorio1, MARTES.atTime(9, 30), 30, EstadoCita.NO_SHOW);

        consultar(vet, servicio30, MARTES)
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00", "09:30")));
    }

    @Test
    void despuesDeUnaCitaMasLargaLosHorariosArrancanDondeTermina() throws Exception {
        // Cita de 45 min (09:00-09:45): el siguiente horario libre de 30 min empieza a las 09:45
        turno(vet, DIA_MARTES, 9, 0, 11, 0);
        cita(vet, consultorio1, MARTES.atTime(9, 0), 45, EstadoCita.EN_SALA_ESPERA);

        consultar(vet, servicio30, MARTES)
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:45", "10:15")));
    }

    @Test
    void unBloqueoDelVeterinarioQuitaSusHorarios() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 11, 0);
        bloqueoRepository.saveAndFlush(BloqueoDisponibilidad.builder()
                .personal(vet).fechaInicio(MARTES.atTime(10, 0)).fechaFin(MARTES.atTime(10, 30))
                .motivo(MotivoBloqueo.CIRUGIA).build());

        consultar(vet, servicio30, MARTES)
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00", "09:30", "10:30")));
    }

    @Test
    void unBloqueoQueCubreTodoElDiaDejaLaListaVacia() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 11, 0);
        bloqueoRepository.saveAndFlush(BloqueoDisponibilidad.builder()
                .personal(vet).fechaInicio(MARTES.minusDays(1).atTime(0, 0)).fechaFin(MARTES.plusDays(2).atTime(0, 0))
                .motivo(MotivoBloqueo.PERSONAL).build());

        consultar(vet, servicio30, MARTES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots", empty()))
                .andExpect(jsonPath("$.motivoSinHorarios").value(containsString("hueco")));
    }

    @Test
    void lasCitasDeOtroVeterinarioNoAfectanPeroSiOcupanConsultorios() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 10, 0);
        // El otro veterinario ocupa solo el Consultorio 1 a las 09:00: queda el 2, el horario sigue libre
        cita(otroVet, consultorio1, MARTES.atTime(9, 0), 30, EstadoCita.PENDIENTE);

        consultar(vet, servicio30, MARTES)
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00", "09:30")));

        // Si ocupa también el Consultorio 2 a esa hora, el horario de las 09:00 desaparece
        cita(otroVet, consultorio2, MARTES.atTime(9, 0), 30, EstadoCita.EN_ATENCION);

        consultar(vet, servicio30, MARTES)
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:30")));
    }

    @Test
    void consultoriosOcupadosPorCitasCanceladasNoCuentan() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 9, 30);
        cita(otroVet, consultorio1, MARTES.atTime(9, 0), 30, EstadoCita.CANCELADA);
        cita(otroVet, consultorio2, MARTES.atTime(9, 0), 30, EstadoCita.NO_SHOW);

        consultar(vet, servicio30, MARTES).andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00")));
    }

    @Test
    void sinConsultoriosActivosDelTipoNoHayHorarios() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 10, 0);
        consultorio1.setActivo(false);
        consultorio2.setActivo(false);
        consultorioRepository.saveAndFlush(consultorio1);
        consultorioRepository.saveAndFlush(consultorio2);

        consultar(vet, servicio30, MARTES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots", empty()))
                .andExpect(jsonPath("$.motivoSinHorarios").value(containsString("consultorios activos")));
    }

    @Test
    void unServicioSinTipoDeConsultorioNoFiltraPorConsultorios() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 9, 30);
        cita(otroVet, consultorio1, MARTES.atTime(9, 0), 30, EstadoCita.PENDIENTE);
        cita(otroVet, consultorio2, MARTES.atTime(9, 0), 30, EstadoCita.PENDIENTE);
        Servicio sinTipo = guardarServicio("Llamada Disp Test", null, 30, true);

        consultar(vet, sinTipo, MARTES).andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00")));
    }

    @Test
    void siLaClinicaNoAbreEseDiaNoHayHorarios() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 11, 0);
        HorarioClinica martes = horarioClinicaRepository.findByDiaSemana(DIA_MARTES).orElseThrow();
        martes.setLaborable(false);
        horarioClinicaRepository.saveAndFlush(martes);

        consultar(vet, servicio30, MARTES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots", empty()))
                .andExpect(jsonPath("$.motivoSinHorarios").value("La clínica no abre ese día"));
    }

    @Test
    void siElVeterinarioNoTieneTurnoEseDiaNoHayHorarios() throws Exception {
        turno(vet, 3, 9, 0, 11, 0); // turno el miércoles, se consulta un martes

        consultar(vet, servicio30, MARTES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots", empty()))
                .andExpect(jsonPath("$.motivoSinHorarios").value("El veterinario no tiene turno ese día"));
    }

    @Test
    void siElServicioDuraMasQueElHuecoNoHayHorarios() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 9, 45);

        consultar(vet, servicio30, MARTES)
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00")));

        Servicio largo = guardarServicio("Cirugia Disp Test", tipoConsultorioRepository.findByNombreIgnoreCase("Consulta")
                .orElseThrow().getIdTipoConsultorio(), 60, true);
        consultar(vet, largo, MARTES)
                .andExpect(jsonPath("$.slots", empty()))
                .andExpect(jsonPath("$.motivoSinHorarios").value(containsString("hueco suficiente")));
    }

    @Test
    void hoyNoSeOfrecenHorariosQueYaPasaron() throws Exception {
        LocalDate hoy = LocalDate.now();
        turno(vet, hoy.getDayOfWeek().getValue() % 7, 0, 0, 23, 59);
        String ahora = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));

        consultar(vet, servicio30, hoy)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slots[*].horaInicio", everyItem(greaterThanOrEqualTo(ahora))));
    }

    @Test
    void lasFechasPasadasSeRechazan() throws Exception {
        consultar(vet, servicio30, LocalDate.now().minusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("fecha pasada")));
    }

    @Test
    void veterinarioOServicioInexistenteDan404() throws Exception {
        mockMvc.perform(get(URL).param("veterinarioId", "999999").param("servicioId", servicio30.getIdServicio().toString())
                .param("fecha", MARTES.toString()).with(user(CORREO_CLIENTE).roles("CLIENTE")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(URL).param("veterinarioId", vet.getIdPersonal().toString()).param("servicioId", "999999")
                .param("fecha", MARTES.toString()).with(user(CORREO_CLIENTE).roles("CLIENTE")))
                .andExpect(status().isNotFound());
    }

    @Test
    void unaPersonaQueNoEsVeterinarioSeRechaza() throws Exception {
        Personal cajero = guardarPersonal("cajero.disp.test@veterinaria.com", Rol.CAJERO, null);

        consultar(cajero, servicio30, MARTES)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("no es veterinario")));
    }

    @Test
    void unVeterinarioDadoDeBajaOUnServicioInactivoSeRechazan() throws Exception {
        Usuario usuarioVet = vet.getUsuario();
        usuarioVet.setActivo(false);
        usuarioRepository.saveAndFlush(usuarioVet);
        consultar(vet, servicio30, MARTES).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("dado de baja")));

        Servicio inactivo = guardarServicio("Inactivo Disp Test", null, 30, false);
        consultar(otroVet, inactivo, MARTES).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("no está activo")));
    }

    @Test
    void faltanParametrosOFechaInvalidaDan400() throws Exception {
        mockMvc.perform(get(URL).param("servicioId", "1").param("fecha", MARTES.toString())
                .with(user(CORREO_CLIENTE).roles("CLIENTE"))).andExpect(status().isBadRequest());
        mockMvc.perform(get(URL).param("veterinarioId", "1").param("servicioId", "1").param("fecha", "10/06/2031")
                .with(user(CORREO_CLIENTE).roles("CLIENTE"))).andExpect(status().isBadRequest());
    }

    @Test
    void cualquierRolConSesionConsultaYSinSesionEs401() throws Exception {
        turno(vet, DIA_MARTES, 9, 0, 9, 30);
        for (String rol : new String[]{"CLIENTE", "CAJERO", "VETERINARIO", "ADMIN"}) {
            mockMvc.perform(get(URL).param("veterinarioId", vet.getIdPersonal().toString())
                    .param("servicioId", servicio30.getIdServicio().toString()).param("fecha", MARTES.toString())
                    .with(user("cualquiera@correo.com").roles(rol)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.slots", hasSize(1)));
        }
        mockMvc.perform(get(URL).param("veterinarioId", vet.getIdPersonal().toString())
                .param("servicioId", servicio30.getIdServicio().toString()).param("fecha", MARTES.toString())
                .with(anonymous())).andExpect(status().isUnauthorized());
    }

    // ----- Ayudas -----

    private ResultActions consultar(Personal veterinario, Servicio servicio, LocalDate fecha) throws Exception {
        return mockMvc.perform(get(URL)
                .param("veterinarioId", veterinario.getIdPersonal().toString())
                .param("servicioId", servicio.getIdServicio().toString())
                .param("fecha", fecha.toString())
                .with(user(CORREO_CLIENTE).roles("CLIENTE")));
    }

    private Personal guardarPersonal(String correo, Rol rol, String cedula) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo).passwordHash("$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000")
                .rol(rol).build());
        return personalRepository.saveAndFlush(Personal.builder()
                .usuario(usuario).nombre("Prueba").apellidos("Disponibilidad").telefono("5552000000")
                .cedulaProfesional(rol == Rol.VETERINARIO ? (cedula != null ? cedula : "CED-X") : null).build());
    }

    private Servicio guardarServicio(String nombre, Integer idTipo, int minutos, boolean activo) {
        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        return servicioRepository.saveAndFlush(Servicio.builder()
                .categoria(categoria).idTipoConsultorio(idTipo).nombre(nombre)
                .duracionMinutos(minutos).precioBase(new BigDecimal("300.00")).activo(activo).build());
    }

    private void turno(Personal personal, int dia, int hIni, int mIni, int hFin, int mFin) {
        horarioPersonalRepository.saveAndFlush(HorarioPersonal.builder()
                .personal(personal).diaSemana(dia)
                .horaInicio(LocalTime.of(hIni, mIni)).horaFin(LocalTime.of(hFin, mFin)).build());
    }

    private Cita cita(Personal veterinario, Consultorio consultorio, LocalDateTime inicio, int minutos, EstadoCita estado) {
        return citaRepository.saveAndFlush(Cita.builder()
                .mascota(mascota).servicio(servicio30).veterinario(veterinario).consultorio(consultorio)
                .fechaHoraInicio(inicio).fechaHoraFin(inicio.plusMinutes(minutos))
                .costoEstimado(new BigDecimal("300.00")).estado(estado).build());
    }
}
