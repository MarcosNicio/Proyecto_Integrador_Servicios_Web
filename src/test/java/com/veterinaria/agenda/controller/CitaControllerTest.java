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
import com.veterinaria.personal.entity.BloqueoDisponibilidad;
import com.veterinaria.personal.entity.HorarioPersonal;
import com.veterinaria.personal.entity.MotivoBloqueo;
import com.veterinaria.personal.entity.Personal;
import com.veterinaria.personal.repository.BloqueoDisponibilidadRepository;
import com.veterinaria.personal.repository.HorarioPersonalRepository;
import com.veterinaria.personal.repository.PersonalRepository;
import com.veterinaria.servicios.entity.CategoriaServicio;
import com.veterinaria.servicios.entity.Servicio;
import com.veterinaria.servicios.entity.TarifaServicio;
import com.veterinaria.servicios.repository.CategoriaServicioRepository;
import com.veterinaria.servicios.repository.ServicioRepository;
import com.veterinaria.servicios.repository.TarifaServicioRepository;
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
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integración de POST /api/citas contra PostgreSQL real: agendado, consultorio asignado,
// costo estimado, doble reserva (409), permisos por rol y propiedad de la mascota, y validaciones.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CitaControllerTest {

    private static final String URL = "/api/citas";
    private static final LocalDate MARTES = LocalDate.of(2031, 6, 10); // dia_semana = 2
    private static final int DIA_MARTES = 2;
    private static final String CORREO_ANA = "ana.citas.test@correo.com";
    private static final String CORREO_BETO = "beto.citas.test@correo.com";
    private static final String HASH = "$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private HorarioPersonalRepository horarioPersonalRepository;
    @Autowired private BloqueoDisponibilidadRepository bloqueoRepository;
    @Autowired private ConsultorioRepository consultorioRepository;
    @Autowired private TipoConsultorioRepository tipoConsultorioRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;
    @Autowired private TarifaServicioRepository tarifaRepository;
    @Autowired private CitaRepository citaRepository;

    private Personal vet;
    private Personal vet2;
    private Personal vet3;
    private Servicio servicio;
    private Mascota firulais; // de Ana, sin peso
    private Mascota michi;    // de Beto

    @BeforeEach
    void preparar() {
        vet = guardarPersonal("vet1.citas.test@veterinaria.com", Rol.VETERINARIO);
        vet2 = guardarPersonal("vet2.citas.test@veterinaria.com", Rol.VETERINARIO);
        vet3 = guardarPersonal("vet3.citas.test@veterinaria.com", Rol.VETERINARIO);
        for (Personal p : new Personal[]{vet, vet2, vet3}) {
            turno(p, DIA_MARTES, 9, 0, 12, 0);
        }
        Cliente ana = guardarCliente(CORREO_ANA, "Ana");
        Cliente beto = guardarCliente(CORREO_BETO, "Beto");
        firulais = guardarMascota(ana, "Firulais", "Perro", null);
        michi = guardarMascota(beto, "Michi", "Gato", null);

        Integer idTipo = tipoConsultorioRepository.findByNombreIgnoreCase("Consulta").orElseThrow().getIdTipoConsultorio();
        servicio = guardarServicio("Consulta Citas Test", idTipo, 30, true);
    }

    @Test
    void clienteAgendaSuMascotaYQuedaPendienteConConsultorioYCosto() throws Exception {
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(9, 30), "Primera visita")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.fechaHoraInicio").value("2031-06-10T09:30:00"))
                .andExpect(jsonPath("$.fechaHoraFin").value("2031-06-10T10:00:00"))
                .andExpect(jsonPath("$.costoEstimado").value(400.00))
                .andExpect(jsonPath("$.idMascota").value(firulais.getIdMascota()))
                .andExpect(jsonPath("$.idVeterinario").value(vet.getIdPersonal()))
                .andExpect(jsonPath("$.nombreConsultorio").value("Consultorio 1"))
                .andExpect(jsonPath("$.nombreTipoConsultorio").value("Consulta"))
                .andExpect(jsonPath("$.notas").value("Primera visita"));
    }

    @Test
    void elCostoUsaLaTarifaDeLaEspecieYElPesoDeLaMascota() throws Exception {
        tarifaRepository.saveAndFlush(TarifaServicio.builder().servicio(servicio).especie("PERRO")
                .pesoMinKg(new BigDecimal("10")).pesoMaxKg(new BigDecimal("25"))
                .precioCalculado(new BigDecimal("550.00")).build());
        firulais.setPesoActualKg(new BigDecimal("12.5"));
        mascotaRepository.saveAndFlush(firulais);

        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(9, 0), null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.costoEstimado").value(550.00));
    }

    @Test
    void conPesoFueraDeTodaTarifaSeCobraElPrecioBase() throws Exception {
        firulais.setPesoActualKg(new BigDecimal("40"));
        mascotaRepository.saveAndFlush(firulais);

        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(9, 0), null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.costoEstimado").value(400.00));
    }

    @Test
    void adminYCajeroAgendanAMascotasDeCualquierCliente() throws Exception {
        guardarPersonal("caja.citas.test@veterinaria.com", Rol.CAJERO);
        agendar("caja.citas.test@veterinaria.com", "CAJERO", michi, servicio, vet, MARTES.atTime(9, 0), null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombreCliente").value("Beto Prueba"));
        agendar("admin@veterinaria.com", "ADMIN", firulais, servicio, vet, MARTES.atTime(9, 30), null)
                .andExpect(status().isCreated());
    }

    @Test
    void unClienteNoPuedeAgendarLaMascotaDeOtro() throws Exception {
        agendar(CORREO_ANA, "CLIENTE", michi, servicio, vet, MARTES.atTime(9, 0), null)
                .andExpect(status().isForbidden());
        // y no se guardó nada
        mockMvc.perform(get("/api/agenda/disponibilidad").param("veterinarioId", vet.getIdPersonal().toString())
                        .param("servicioId", servicio.getIdServicio().toString()).param("fecha", MARTES.toString())
                        .with(user(CORREO_ANA).roles("CLIENTE")))
                .andExpect(jsonPath("$.slots[0].horaInicio").value("09:00"));
    }

    @Test
    void elVeterinarioNoPuedeAgendarYSinSesionEs401() throws Exception {
        agendar("vet1.citas.test@veterinaria.com", "VETERINARIO", firulais, servicio, vet, MARTES.atTime(9, 0), null)
                .andExpect(status().isForbidden());
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo(firulais, servicio, vet, MARTES.atTime(9, 0), null)).with(anonymous()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void elHorarioAgendadoDejaDeAparecerEnLaDisponibilidad() throws Exception {
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(9, 30), null).andExpect(status().isCreated());

        mockMvc.perform(get("/api/agenda/disponibilidad").param("veterinarioId", vet.getIdPersonal().toString())
                        .param("servicioId", servicio.getIdServicio().toString()).param("fecha", MARTES.toString())
                        .with(user(CORREO_ANA).roles("CLIENTE")))
                .andExpect(jsonPath("$.slots[*].horaInicio").value(contains("09:00", "10:00", "10:30", "11:00", "11:30")));
    }

    @Test
    void agendarElMismoHorarioConElMismoVeterinarioDa409() throws Exception {
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(9, 0), null).andExpect(status().isCreated());

        agendar("admin@veterinaria.com", "ADMIN", michi, servicio, vet, MARTES.atTime(9, 0), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El veterinario no está disponible en ese horario"));
        // un horario que solo se encima a medias también se rechaza
        agendar("admin@veterinaria.com", "ADMIN", michi, servicio, vet, MARTES.atTime(9, 15), null)
                .andExpect(status().isConflict());
        // el horario contiguo sí se puede
        agendar("admin@veterinaria.com", "ADMIN", michi, servicio, vet, MARTES.atTime(9, 30), null)
                .andExpect(status().isCreated());
    }

    @Test
    void unaCitaCanceladaOUnNoShowLiberanElHorario() throws Exception {
        citaRepository.saveAndFlush(citaDe(vet, null, MARTES.atTime(9, 0), EstadoCita.CANCELADA));
        citaRepository.saveAndFlush(citaDe(vet, null, MARTES.atTime(9, 30), EstadoCita.NO_SHOW));

        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(9, 0), null).andExpect(status().isCreated());
        agendar(CORREO_BETO, "CLIENTE", michi, servicio, vet, MARTES.atTime(9, 30), null).andExpect(status().isCreated());
    }

    @Test
    void cadaCitaSimultaneaTomaUnConsultorioDistintoYSinConsultoriosLibresDa409() throws Exception {
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(10, 0), null)
                .andExpect(jsonPath("$.nombreConsultorio").value("Consultorio 1"));
        agendar(CORREO_BETO, "CLIENTE", michi, servicio, vet2, MARTES.atTime(10, 0), null)
                .andExpect(jsonPath("$.nombreConsultorio").value("Consultorio 2"));

        agendar("admin@veterinaria.com", "ADMIN", firulais, servicio, vet3, MARTES.atTime(10, 0), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("consultorio libre")));
    }

    @Test
    void unServicioSinTipoDeConsultorioSeAgendaSinConsultorio() throws Exception {
        Servicio sinTipo = guardarServicio("Llamada Citas Test", null, 30, true);

        agendar(CORREO_ANA, "CLIENTE", firulais, sinTipo, vet, MARTES.atTime(9, 0), null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idConsultorio").value(nullValue()));
    }

    @Test
    void fueraDelTurnoOQueNoCabeEnElTurnoDa409() throws Exception {
        // turno 09:00-12:00: antes del turno, después del turno y una cita que se pasa del final
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(8, 0), null).andExpect(status().isConflict());
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(12, 0), null).andExpect(status().isConflict());
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(11, 45), null).andExpect(status().isConflict());
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(11, 30), null).andExpect(status().isCreated());
    }

    @Test
    void unBloqueoDelVeterinarioImpideAgendar() throws Exception {
        bloqueoRepository.saveAndFlush(BloqueoDisponibilidad.builder().personal(vet)
                .fechaInicio(MARTES.atTime(10, 0)).fechaFin(MARTES.atTime(11, 0)).motivo(MotivoBloqueo.CIRUGIA).build());

        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(10, 30), null).andExpect(status().isConflict());
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(11, 0), null).andExpect(status().isCreated());
    }

    @Test
    void siLaClinicaNoAbreEseDiaDa409() throws Exception {
        // Se agenda un domingo (dia 0) para el cual el veterinario no tiene turno
        LocalDate domingo = MARTES.plusDays(5);
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, domingo.atTime(10, 0), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El veterinario no tiene turno ese día"));
    }

    @Test
    void fechasPasadasOConSegundosSeRechazan() throws Exception {
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, LocalDateTime.now().minusDays(1).withSecond(0).withNano(0), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("pasadas")));
        agendar(CORREO_ANA, "CLIENTE", firulais, servicio, vet, MARTES.atTime(9, 0, 30), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("sin segundos")));
    }

    @Test
    void mascotaServicioOVeterinarioInexistentesDan404() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idMascota\":999999,\"idServicio\":" + servicio.getIdServicio() + ",\"idVeterinario\":"
                                + vet.getIdPersonal() + ",\"fechaHoraInicio\":\"2031-06-10T09:00:00\"}")
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idMascota\":" + firulais.getIdMascota() + ",\"idServicio\":999999,\"idVeterinario\":"
                                + vet.getIdPersonal() + ",\"fechaHoraInicio\":\"2031-06-10T09:00:00\"}")
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idMascota\":" + firulais.getIdMascota() + ",\"idServicio\":" + servicio.getIdServicio()
                                + ",\"idVeterinario\":999999,\"fechaHoraInicio\":\"2031-06-10T09:00:00\"}")
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void mascotaDeBajaServicioInactivoOPersonaQueNoEsVeterinarioDan400() throws Exception {
        firulais.setActivo(false);
        mascotaRepository.saveAndFlush(firulais);
        agendar("admin@veterinaria.com", "ADMIN", firulais, servicio, vet, MARTES.atTime(9, 0), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("dada de baja")));

        Servicio inactivo = guardarServicio("Inactivo Citas Test", null, 30, false);
        agendar("admin@veterinaria.com", "ADMIN", michi, inactivo, vet, MARTES.atTime(9, 0), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("no está activo")));

        Personal cajero = guardarPersonal("cajero.citas.test@veterinaria.com", Rol.CAJERO);
        agendar("admin@veterinaria.com", "ADMIN", michi, servicio, cajero, MARTES.atTime(9, 0), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("no es veterinario")));
    }

    @Test
    void camposFaltantesOTextoMuyLargoDan400() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{}")
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.idMascota").exists())
                .andExpect(jsonPath("$.errors.idServicio").exists())
                .andExpect(jsonPath("$.errors.idVeterinario").exists())
                .andExpect(jsonPath("$.errors.fechaHoraInicio").exists());

        agendar("admin@veterinaria.com", "ADMIN", firulais, servicio, vet, MARTES.atTime(9, 0), "x".repeat(2001))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.notas").exists());
    }

    // ----- Ayudas -----

    private ResultActions agendar(String correo, String rol, Mascota m, Servicio s, Personal v,
                                  LocalDateTime inicio, String notas) throws Exception {
        return mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo(m, s, v, inicio, notas)).with(user(correo).roles(rol)));
    }

    private String cuerpo(Mascota m, Servicio s, Personal v, LocalDateTime inicio, String notas) {
        return "{\"idMascota\":" + m.getIdMascota() + ",\"idServicio\":" + s.getIdServicio()
                + ",\"idVeterinario\":" + v.getIdPersonal() + ",\"fechaHoraInicio\":\"" + inicio + "\""
                + (notas != null ? ",\"notas\":\"" + notas + "\"" : "") + "}";
    }

    private Cita citaDe(Personal v, Consultorio consultorio, LocalDateTime inicio, EstadoCita estado) {
        return Cita.builder().mascota(firulais).servicio(servicio).veterinario(v).consultorio(consultorio)
                .fechaHoraInicio(inicio).fechaHoraFin(inicio.plusMinutes(30))
                .costoEstimado(new BigDecimal("400.00")).estado(estado).build();
    }

    private Personal guardarPersonal(String correo, Rol rol) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(rol).build());
        return personalRepository.saveAndFlush(Personal.builder().usuario(usuario).nombre("Prueba")
                .apellidos("Citas").telefono("5552000000")
                .cedulaProfesional(rol == Rol.VETERINARIO ? "CED-C-" + correo.hashCode() : null).build());
    }

    private Cliente guardarCliente(String correo, String nombre) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(Rol.CLIENTE).build());
        return clienteRepository.saveAndFlush(Cliente.builder().idUsuario(usuario.getIdUsuario())
                .nombre(nombre).apellidos("Prueba").telefono("5551000" + Math.abs(correo.hashCode() % 1000)).build());
    }

    private Mascota guardarMascota(Cliente cliente, String nombre, String especie, BigDecimal peso) {
        return mascotaRepository.saveAndFlush(Mascota.builder().cliente(cliente).nombre(nombre).especie(especie)
                .sexo(SexoMascota.MACHO).pesoActualKg(peso).activo(true).build());
    }

    private Servicio guardarServicio(String nombre, Integer idTipo, int minutos, boolean activo) {
        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        return servicioRepository.saveAndFlush(Servicio.builder().categoria(categoria).idTipoConsultorio(idTipo)
                .nombre(nombre).duracionMinutos(minutos).precioBase(new BigDecimal("400.00")).activo(activo).build());
    }

    private void turno(Personal personal, int dia, int hIni, int mIni, int hFin, int mFin) {
        horarioPersonalRepository.saveAndFlush(HorarioPersonal.builder().personal(personal).diaSemana(dia)
                .horaInicio(LocalTime.of(hIni, mIni)).horaFin(LocalTime.of(hFin, mFin)).build());
    }
}
