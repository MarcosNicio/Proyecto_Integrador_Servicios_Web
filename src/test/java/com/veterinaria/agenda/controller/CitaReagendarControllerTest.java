package com.veterinaria.agenda.controller;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.Consultorio;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.agenda.repository.ConsultorioRepository;
import com.veterinaria.agenda.repository.TipoConsultorioRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.personal.entity.HorarioPersonal;
import com.veterinaria.personal.entity.Personal;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integración de PUT /api/citas/{id}/reagendar contra PostgreSQL real: mover una cita
// pendiente de horario o de veterinario, conservar o cambiar el consultorio, estados que no se pueden
// mover, permisos por rol y propiedad de la cita, y validaciones.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CitaReagendarControllerTest {

    private static final LocalDate MARTES = LocalDate.of(2031, 6, 10); // dia_semana = 2
    private static final int DIA_MARTES = 2;
    private static final String CORREO_ANA = "ana.reag.test@correo.com";
    private static final String CORREO_BETO = "beto.reag.test@correo.com";
    private static final String HASH = "$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private HorarioPersonalRepository horarioPersonalRepository;
    @Autowired private ConsultorioRepository consultorioRepository;
    @Autowired private TipoConsultorioRepository tipoConsultorioRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;
    @Autowired private CitaRepository citaRepository;

    private Personal vet;
    private Personal vet2;
    private Servicio servicio;
    private Mascota firulais; // de Ana
    private Mascota michi;    // de Beto
    private Consultorio consultorio1;
    private Consultorio consultorio2;

    @BeforeEach
    void preparar() {
        vet = guardarPersonal("vet1.reag.test@veterinaria.com", Rol.VETERINARIO);
        vet2 = guardarPersonal("vet2.reag.test@veterinaria.com", Rol.VETERINARIO);
        turno(vet, DIA_MARTES, 9, 0, 12, 0);
        turno(vet2, DIA_MARTES, 9, 0, 12, 0);
        Cliente ana = guardarCliente(CORREO_ANA, "Ana");
        Cliente beto = guardarCliente(CORREO_BETO, "Beto");
        firulais = guardarMascota(ana, "Firulais");
        michi = guardarMascota(beto, "Michi");
        consultorio1 = consultorioRepository.findByNombreIgnoreCase("Consultorio 1").orElseThrow();
        consultorio2 = consultorioRepository.findByNombreIgnoreCase("Consultorio 2").orElseThrow();
        Integer idTipo = tipoConsultorioRepository.findByNombreIgnoreCase("Consulta").orElseThrow().getIdTipoConsultorio();
        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        servicio = servicioRepository.saveAndFlush(Servicio.builder().categoria(categoria).idTipoConsultorio(idTipo)
                .nombre("Consulta Reagendar Test").duracionMinutos(30).precioBase(new BigDecimal("400.00")).activo(true).build());
    }

    @Test
    void elClienteMueveSuCitaPendienteYSoloCambiaElHorario() throws Exception {
        Cita cita = guardarCita(firulais, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);

        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(10, 30), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCita").value(cita.getIdCita()))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.fechaHoraInicio").value("2031-06-10T10:30:00"))
                .andExpect(jsonPath("$.fechaHoraFin").value("2031-06-10T11:00:00"))
                .andExpect(jsonPath("$.costoEstimado").value(400.00))
                .andExpect(jsonPath("$.idVeterinario").value(vet.getIdPersonal()))
                .andExpect(jsonPath("$.nombreConsultorio").value("Consultorio 1"));
    }

    @Test
    void sePuedeMoverUnaCitaDentroDeSuPropioHorario() throws Exception {
        Cita cita = guardarCita(firulais, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);

        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(9, 15), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechaHoraInicio").value("2031-06-10T09:15:00"));
        // y reagendar al mismo horario no es un error
        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(9, 15), null).andExpect(status().isOk());
    }

    @Test
    void unHorarioOcupadoPorOtraCitaDa409YElContiguoSePermite() throws Exception {
        Cita cita = guardarCita(firulais, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);
        guardarCita(michi, vet, consultorio2, MARTES.atTime(10, 0), EstadoCita.PENDIENTE);

        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(10, 0), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El veterinario no está disponible en ese horario"));
        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(10, 15), null).andExpect(status().isConflict());
        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(10, 30), null).andExpect(status().isOk());
    }

    @Test
    void elHorarioQueSeLiberaQuedaDisponibleParaOtraCita() throws Exception {
        Cita cita = guardarCita(firulais, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);
        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(11, 0), null).andExpect(status().isOk());

        mockMvc.perform(post("/api/citas").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idMascota\":" + michi.getIdMascota() + ",\"idServicio\":" + servicio.getIdServicio()
                                + ",\"idVeterinario\":" + vet.getIdPersonal() + ",\"fechaHoraInicio\":\"2031-06-10T09:00:00\"}")
                        .with(user(CORREO_BETO).roles("CLIENTE")))
                .andExpect(status().isCreated());
    }

    @Test
    void sePuedeCambiarDeVeterinarioSiTieneElHorarioLibre() throws Exception {
        Cita cita = guardarCita(firulais, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);

        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(9, 0), vet2.getIdPersonal())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idVeterinario").value(vet2.getIdPersonal()));

        // El segundo veterinario ya no tiene ese horario libre
        Cita otra = guardarCita(michi, vet, consultorio2, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);
        reagendar(CORREO_BETO, "CLIENTE", otra, MARTES.atTime(9, 0), vet2.getIdPersonal())
                .andExpect(status().isConflict());
    }

    @Test
    void cambiarAUnVeterinarioSinTurnoDa409() throws Exception {
        Personal sinTurno = guardarPersonal("vet3.reag.test@veterinaria.com", Rol.VETERINARIO);
        Cita cita = guardarCita(firulais, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);

        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(9, 0), sinTurno.getIdPersonal())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El veterinario no tiene turno ese día"));
    }

    @Test
    void conservaSuConsultorioSiSigueLibreYCambiaSiSeOcupo() throws Exception {
        Cita cita = guardarCita(firulais, vet, consultorio2, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);
        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(10, 0), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreConsultorio").value("Consultorio 2"));

        // A las 11:00 el Consultorio 2 está ocupado por otro veterinario: pasa al Consultorio 1
        guardarCita(michi, vet2, consultorio2, MARTES.atTime(11, 0), EstadoCita.PENDIENTE);
        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(11, 0), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreConsultorio").value("Consultorio 1"));
    }

    @Test
    void sinConsultorioLibreEnElNuevoHorarioDa409() throws Exception {
        Cita cita = guardarCita(firulais, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);
        guardarCita(michi, vet2, consultorio1, MARTES.atTime(11, 0), EstadoCita.PENDIENTE);
        guardarCita(michi, vet2, consultorio2, MARTES.atTime(11, 30).minusMinutes(30), EstadoCita.EN_ATENCION);

        reagendar(CORREO_ANA, "CLIENTE", cita, MARTES.atTime(11, 0), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("consultorio libre")));
    }

    @Test
    void soloSePuedeReagendarUnaCitaPendiente() throws Exception {
        for (EstadoCita estado : new EstadoCita[]{EstadoCita.EN_SALA_ESPERA, EstadoCita.EN_ATENCION,
                EstadoCita.COMPLETADA, EstadoCita.CANCELADA, EstadoCita.NO_SHOW}) {
            Cita cita = guardarCita(firulais, vet, null, MARTES.atTime(9, 0).plusMinutes(0), estado);
            reagendar("admin@veterinaria.com", "ADMIN", cita, MARTES.atTime(11, 0), null)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(containsString(estado.name())));
        }
    }

    @Test
    void elClienteNoPuedeMoverLaCitaDeOtro() throws Exception {
        Cita deBeto = guardarCita(michi, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);

        reagendar(CORREO_ANA, "CLIENTE", deBeto, MARTES.atTime(10, 0), null).andExpect(status().isForbidden());
        // la cita sigue donde estaba
        reagendar(CORREO_BETO, "CLIENTE", deBeto, MARTES.atTime(9, 0), null).andExpect(status().isOk());
    }

    @Test
    void adminYCajeroReagendanCitasDeCualquierClienteElVeterinarioNoYSinSesionEs401() throws Exception {
        Cita cita = guardarCita(michi, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);
        guardarPersonal("caja.reag.test@veterinaria.com", Rol.CAJERO);

        reagendar("caja.reag.test@veterinaria.com", "CAJERO", cita, MARTES.atTime(10, 0), null).andExpect(status().isOk());
        reagendar("admin@veterinaria.com", "ADMIN", cita, MARTES.atTime(10, 30), null).andExpect(status().isOk());
        reagendar("vet1.reag.test@veterinaria.com", "VETERINARIO", cita, MARTES.atTime(11, 0), null)
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/citas/" + cita.getIdCita() + "/reagendar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fechaHoraInicio\":\"2031-06-10T11:00:00\"}").with(anonymous()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void citaOVeterinarioInexistentesDan404() throws Exception {
        mockMvc.perform(put("/api/citas/999999/reagendar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fechaHoraInicio\":\"2031-06-10T10:00:00\"}").with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isNotFound());

        Cita cita = guardarCita(firulais, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);
        reagendar("admin@veterinaria.com", "ADMIN", cita, MARTES.atTime(10, 0), 999999).andExpect(status().isNotFound());
    }

    @Test
    void validacionesDeFechaYDeVeterinario() throws Exception {
        Cita cita = guardarCita(firulais, vet, consultorio1, MARTES.atTime(9, 0), EstadoCita.PENDIENTE);
        Personal cajero = guardarPersonal("cajero.reag.test@veterinaria.com", Rol.CAJERO);

        reagendar("admin@veterinaria.com", "ADMIN", cita, LocalDateTime.now().minusDays(1).withSecond(0).withNano(0), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("pasadas")));
        reagendar("admin@veterinaria.com", "ADMIN", cita, MARTES.atTime(10, 0, 30), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("sin segundos")));
        reagendar("admin@veterinaria.com", "ADMIN", cita, MARTES.atTime(10, 0), cajero.getIdPersonal())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("no es veterinario")));
        mockMvc.perform(put("/api/citas/" + cita.getIdCita() + "/reagendar").contentType(MediaType.APPLICATION_JSON)
                        .content("{}").with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.fechaHoraInicio").exists());
    }

    // ----- Ayudas -----

    private ResultActions reagendar(String correo, String rol, Cita cita, LocalDateTime inicio, Integer idVeterinario) throws Exception {
        String cuerpo = "{\"fechaHoraInicio\":\"" + inicio + "\""
                + (idVeterinario != null ? ",\"idVeterinario\":" + idVeterinario : "") + "}";
        return mockMvc.perform(put("/api/citas/" + cita.getIdCita() + "/reagendar")
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo).with(user(correo).roles(rol)));
    }

    private Cita guardarCita(Mascota mascota, Personal v, Consultorio consultorio, LocalDateTime inicio, EstadoCita estado) {
        return citaRepository.saveAndFlush(Cita.builder().mascota(mascota).servicio(servicio).veterinario(v)
                .consultorio(consultorio).fechaHoraInicio(inicio).fechaHoraFin(inicio.plusMinutes(30))
                .costoEstimado(new BigDecimal("400.00")).estado(estado).build());
    }

    private Personal guardarPersonal(String correo, Rol rol) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(rol).build());
        return personalRepository.saveAndFlush(Personal.builder().usuario(usuario).nombre("Prueba")
                .apellidos("Reagendar").telefono("5552000000")
                .cedulaProfesional(rol == Rol.VETERINARIO ? "CED-R-" + Math.abs(correo.hashCode()) : null).build());
    }

    private Cliente guardarCliente(String correo, String nombre) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(Rol.CLIENTE).build());
        return clienteRepository.saveAndFlush(Cliente.builder().idUsuario(usuario.getIdUsuario())
                .nombre(nombre).apellidos("Prueba").telefono("5551000" + Math.abs(correo.hashCode() % 1000)).build());
    }

    private Mascota guardarMascota(Cliente cliente, String nombre) {
        return mascotaRepository.saveAndFlush(Mascota.builder().cliente(cliente).nombre(nombre).especie("Perro")
                .sexo(SexoMascota.MACHO).activo(true).build());
    }

    private void turno(Personal personal, int dia, int hIni, int mIni, int hFin, int mFin) {
        horarioPersonalRepository.saveAndFlush(HorarioPersonal.builder().personal(personal).diaSemana(dia)
                .horaInicio(LocalTime.of(hIni, mIni)).horaFin(LocalTime.of(hFin, mFin)).build());
    }
}
