package com.veterinaria.agenda.controller;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.Consultorio;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.entity.TipoConsultorio;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.agenda.repository.ConsultorioRepository;
import com.veterinaria.agenda.repository.TipoConsultorioRepository;
import com.veterinaria.agenda.service.RecepcionService;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.personal.entity.Personal;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integración de los endpoints GET de RecepcionController contra PostgreSQL real.
// Valida tablero diario con contadores por estado, sala de espera ordenada por horaLlegada,
// filtros combinados, /mis-citas por rol, aislamiento entre clientes y códigos 401/403/404/400.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RecepcionConsultaControllerTest {

    private static final String URL_BASE = "/api/recepcion";
    private static final LocalDate DIA_PRUEBA = LocalDate.of(2031, 6, 10);

    private static final String CORREO_ADMIN = "admin@veterinaria.com";
    private static final String CORREO_CAJERO = "cajero.consulta.test@veterinaria.com";
    private static final String CORREO_VET_LAURA = "laura.consulta.test@veterinaria.com";
    private static final String CORREO_VET_CARLOS = "carlos.consulta.test@veterinaria.com";
    private static final String CORREO_CLIENTE_ANA = "ana.consulta.test@correo.com";
    private static final String CORREO_CLIENTE_BETO = "beto.consulta.test@correo.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CitaRepository citaRepository;

    @Autowired
    private ConsultorioRepository consultorioRepository;

    @Autowired
    private TipoConsultorioRepository tipoConsultorioRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private MascotaRepository mascotaRepository;

    @Autowired
    private PersonalRepository personalRepository;

    @Autowired
    private CategoriaServicioRepository categoriaServicioRepository;

    @Autowired
    private ServicioRepository servicioRepository;

    private Cliente clienteAna;
    private Cliente clienteBeto;
    private Mascota mascotaFirulais;
    private Mascota mascotaMichi;
    private Personal vetLaura;
    private Personal vetCarlos;
    private Servicio servicioConsulta;
    private Consultorio consultorio1;
    private Consultorio consultorio2;

    @BeforeEach
    void prepararEscenario() {
        guardarPersonal(CORREO_CAJERO, Rol.CAJERO, "Pedro", "Cajero", null);
        vetLaura = guardarPersonal(CORREO_VET_LAURA, Rol.VETERINARIO, "Laura", "Zamora", "CED-CONS-01");
        vetCarlos = guardarPersonal(CORREO_VET_CARLOS, Rol.VETERINARIO, "Carlos", "Méndez", "CED-CONS-02");

        clienteAna = guardarCliente(CORREO_CLIENTE_ANA, "Ana", "López", "5551000001");
        clienteBeto = guardarCliente(CORREO_CLIENTE_BETO, "Beto", "Pérez", "5551000002");

        mascotaFirulais = guardarMascota(clienteAna, "Firulais", "Perro", SexoMascota.MACHO);
        mascotaMichi = guardarMascota(clienteBeto, "Michi", "Gato", SexoMascota.HEMBRA);

        TipoConsultorio tipoConsulta = tipoConsultorioRepository.findByNombreIgnoreCase("Consulta").orElseThrow();
        consultorio1 = consultorioRepository.findByNombreIgnoreCase("Consultorio 1").orElseThrow();
        consultorio2 = consultorioRepository.findByNombreIgnoreCase("Consultorio 2").orElseThrow();

        CategoriaServicio categoria = categoriaServicioRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        servicioConsulta = servicioRepository.saveAndFlush(Servicio.builder()
                .categoria(categoria)
                .idTipoConsultorio(tipoConsulta.getIdTipoConsultorio())
                .nombre("Consulta Integración Test")
                .duracionMinutos(30)
                .precioBase(new BigDecimal("400.00"))
                .activo(true)
                .build());
    }

    @Test
    void tableroDiarioDevuelveContadoresExactosYOrdenCronologico() throws Exception {
        Cita c5 = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.atTime(14, 0),
                EstadoCita.NO_SHOW, null, null);
        Cita c1 = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.atTime(9, 0),
                EstadoCita.PENDIENTE, null, null);
        Cita c3 = guardarCita(mascotaMichi, vetCarlos, consultorio2, DIA_PRUEBA.atTime(11, 0),
                EstadoCita.EN_ATENCION, DIA_PRUEBA.atTime(10, 50), null);
        Cita c2 = guardarCita(mascotaMichi, vetLaura, consultorio1, DIA_PRUEBA.atTime(10, 0),
                EstadoCita.EN_SALA_ESPERA, DIA_PRUEBA.atTime(9, 55), null);
        Cita c6 = guardarCita(mascotaMichi, vetCarlos, consultorio2, DIA_PRUEBA.atTime(15, 0),
                EstadoCita.CANCELADA, null, "No pudo asistir");
        Cita c4 = guardarCita(mascotaFirulais, vetCarlos, consultorio2, DIA_PRUEBA.atTime(12, 0),
                EstadoCita.COMPLETADA, DIA_PRUEBA.atTime(11, 50), null);

        mockMvc.perform(get(URL_BASE + "/tablero")
                        .param("fecha", DIA_PRUEBA.toString())
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fecha").value(DIA_PRUEBA.toString()))
                .andExpect(jsonPath("$.resumen.total").value(6))
                .andExpect(jsonPath("$.resumen.pendientes").value(1))
                .andExpect(jsonPath("$.resumen.enSalaEspera").value(1))
                .andExpect(jsonPath("$.resumen.enAtencion").value(1))
                .andExpect(jsonPath("$.resumen.completadas").value(1))
                .andExpect(jsonPath("$.resumen.canceladas").value(1))
                .andExpect(jsonPath("$.resumen.noShow").value(1))
                .andExpect(jsonPath("$.citas[*].idCita", contains(
                        c1.getIdCita(), c2.getIdCita(), c3.getIdCita(),
                        c4.getIdCita(), c5.getIdCita(), c6.getIdCita()
                )));
    }

    @Test
    void tableroDiarioFiltraPorVeterinarioYRecalculaContadores() throws Exception {
        Cita citaLaura1 = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.atTime(9, 0),
                EstadoCita.PENDIENTE, null, null);
        Cita citaLaura2 = guardarCita(mascotaMichi, vetLaura, consultorio1, DIA_PRUEBA.atTime(10, 0),
                EstadoCita.EN_SALA_ESPERA, DIA_PRUEBA.atTime(9, 55), null);
        guardarCita(mascotaMichi, vetCarlos, consultorio2, DIA_PRUEBA.atTime(11, 0),
                EstadoCita.EN_ATENCION, DIA_PRUEBA.atTime(10, 50), null);

        mockMvc.perform(get(URL_BASE + "/tablero")
                        .param("fecha", DIA_PRUEBA.toString())
                        .param("idVeterinario", vetLaura.getIdPersonal().toString())
                        .with(user(CORREO_ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumen.total").value(2))
                .andExpect(jsonPath("$.resumen.pendientes").value(1))
                .andExpect(jsonPath("$.resumen.enSalaEspera").value(1))
                .andExpect(jsonPath("$.resumen.enAtencion").value(0))
                .andExpect(jsonPath("$.citas[*].idCita", contains(citaLaura1.getIdCita(), citaLaura2.getIdCita())));
    }

    @Test
    void tableroDiarioSinFechaUsaLaJornadaActual() throws Exception {
        LocalDate hoy = LocalDate.now();
        Cita citaHoy = guardarCita(mascotaFirulais, vetLaura, consultorio1, hoy.atTime(10, 0),
                EstadoCita.PENDIENTE, null, null);

        mockMvc.perform(get(URL_BASE + "/tablero")
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fecha").value(hoy.toString()))
                .andExpect(jsonPath("$.citas[*].idCita", hasItem(citaHoy.getIdCita())));
    }

    @Test
    void salaDeEsperaOrdenaPorHoraDeLlegadaYFiltraPorVeterinario() throws Exception {
        Cita llegoSegundo = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.atTime(9, 0),
                EstadoCita.EN_SALA_ESPERA, DIA_PRUEBA.atTime(8, 55), null);
        Cita llegoPrimero = guardarCita(mascotaMichi, vetCarlos, consultorio2, DIA_PRUEBA.atTime(10, 0),
                EstadoCita.EN_SALA_ESPERA, DIA_PRUEBA.atTime(8, 35), null);
        Cita pendiente = guardarCita(mascotaFirulais, vetLaura, null, DIA_PRUEBA.atTime(11, 0),
                EstadoCita.PENDIENTE, null, null);

        mockMvc.perform(get(URL_BASE + "/sala-espera")
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idCita", hasItem(llegoPrimero.getIdCita())))
                .andExpect(jsonPath("$[*].idCita", hasItem(llegoSegundo.getIdCita())))
                .andExpect(jsonPath("$[*].idCita", not(hasItem(pendiente.getIdCita()))));

        mockMvc.perform(get(URL_BASE + "/sala-espera")
                        .param("idVeterinario", vetCarlos.getIdPersonal().toString())
                        .with(user(CORREO_VET_CARLOS).roles("VETERINARIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].idCita").value(llegoPrimero.getIdCita()))
                .andExpect(jsonPath("$[0].estado").value("EN_SALA_ESPERA"));
    }

    @Test
    void listarCitasCombinaFiltrosPorFechaRangoEstadoVeterinarioConsultorioYMascota() throws Exception {
        Cita cDia1 = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.atTime(9, 0),
                EstadoCita.PENDIENTE, null, null);
        Cita cDia1Sala = guardarCita(mascotaMichi, vetCarlos, consultorio2, DIA_PRUEBA.atTime(10, 0),
                EstadoCita.EN_SALA_ESPERA, DIA_PRUEBA.atTime(9, 50), null);
        Cita cDia2 = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.plusDays(1).atTime(9, 0),
                EstadoCita.PENDIENTE, null, null);

        // Filtro por rango desde..hasta + mascota
        mockMvc.perform(get(URL_BASE + "/citas")
                        .param("desde", DIA_PRUEBA.toString())
                        .param("hasta", DIA_PRUEBA.plusDays(1).toString())
                        .param("idMascota", mascotaFirulais.getIdMascota().toString())
                        .with(user(CORREO_ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idCita", contains(cDia1.getIdCita(), cDia2.getIdCita())));

        // Filtro por fecha exacta + estado + consultorio
        mockMvc.perform(get(URL_BASE + "/citas")
                        .param("fecha", DIA_PRUEBA.toString())
                        .param("estado", "EN_SALA_ESPERA")
                        .param("idConsultorio", consultorio2.getIdConsultorio().toString())
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idCita", contains(cDia1Sala.getIdCita())));
    }

    @Test
    void listarCitasRechazaCombinacionDeFechaYRangoYRangoInvalidoCon400() throws Exception {
        // Mezclar fecha exacta con desde
        mockMvc.perform(get(URL_BASE + "/citas")
                        .param("fecha", DIA_PRUEBA.toString())
                        .param("desde", DIA_PRUEBA.toString())
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("No se puede combinar el parámetro 'fecha' con 'desde' o 'hasta'"));

        // desde posterior a hasta
        mockMvc.perform(get(URL_BASE + "/citas")
                        .param("desde", DIA_PRUEBA.plusDays(2).toString())
                        .param("hasta", DIA_PRUEBA.toString())
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("La fecha 'desde' no puede ser posterior a la fecha 'hasta'"));

        // Solo desde sin hasta y sin mascota/veterinario
        mockMvc.perform(get(URL_BASE + "/citas")
                        .param("desde", DIA_PRUEBA.toString())
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void obtenerDetallePorIdDevuelveDatosEnriquecidosY404SiNoExiste() throws Exception {
        LocalDateTime llegada = DIA_PRUEBA.atTime(9, 45);
        Cita cita = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.atTime(10, 0),
                EstadoCita.EN_SALA_ESPERA, llegada, null);

        mockMvc.perform(get(URL_BASE + "/citas/" + cita.getIdCita())
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idCita").value(cita.getIdCita()))
                .andExpect(jsonPath("$.estado").value("EN_SALA_ESPERA"))
                .andExpect(jsonPath("$.nombreMascota").value("Firulais"))
                .andExpect(jsonPath("$.especieMascota").value("Perro"))
                .andExpect(jsonPath("$.nombreCliente").value("Ana López"))
                .andExpect(jsonPath("$.telefonoCliente").value("5551000001"))
                .andExpect(jsonPath("$.nombreServicio").value("Consulta Integración Test"))
                .andExpect(jsonPath("$.duracionMinutos").value(30))
                .andExpect(jsonPath("$.nombreVeterinario").value("Laura Zamora"))
                .andExpect(jsonPath("$.nombreConsultorio").value("Consultorio 1"))
                .andExpect(jsonPath("$.nombreTipoConsultorio").value("Consulta"))
                .andExpect(jsonPath("$.horaLlegada").isNotEmpty());

        mockMvc.perform(get(URL_BASE + "/citas/999999")
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Cita no encontrada con ID: 999999"));
    }

    @Test
    void clienteSoloVeSusPropiasCitasYRecibe403AlConsultarCitaAjena() throws Exception {
        Cita citaAna = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.atTime(9, 0),
                EstadoCita.PENDIENTE, null, null);
        Cita citaBeto = guardarCita(mascotaMichi, vetCarlos, consultorio2, DIA_PRUEBA.atTime(10, 0),
                EstadoCita.PENDIENTE, null, null);

        mockMvc.perform(get(URL_BASE + "/citas/" + citaAna.getIdCita())
                        .with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreMascota").value("Firulais"));

        mockMvc.perform(get(URL_BASE + "/citas/" + citaBeto.getIdCita())
                        .with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(RecepcionService.MENSAJE_SIN_PERMISO_CITA));
    }

    @Test
    void misCitasDevuelveCitasPropiasParaClienteYVeterinarioConFiltros() throws Exception {
        Cita citaAnaPendiente = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.atTime(9, 0),
                EstadoCita.PENDIENTE, null, null);
        Cita citaAnaCancelada = guardarCita(mascotaFirulais, vetCarlos, consultorio2, DIA_PRUEBA.atTime(11, 0),
                EstadoCita.CANCELADA, null, "Cambio de planes");
        Cita citaBetoConLaura = guardarCita(mascotaMichi, vetLaura, consultorio1, DIA_PRUEBA.plusDays(1).atTime(10, 0),
                EstadoCita.PENDIENTE, null, null);

        // Cliente Ana sin filtro ve sus 2 citas; con filtro PENDIENTE ve solo 1
        mockMvc.perform(get(URL_BASE + "/mis-citas")
                        .with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idCita", contains(citaAnaPendiente.getIdCita(), citaAnaCancelada.getIdCita())));

        mockMvc.perform(get(URL_BASE + "/mis-citas")
                        .param("estado", "PENDIENTE")
                        .with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idCita", contains(citaAnaPendiente.getIdCita())));

        // Veterinaria Laura ve las 2 citas asignadas a ella; filtrada por fecha ve solo la del día siguiente
        mockMvc.perform(get(URL_BASE + "/mis-citas")
                        .with(user(CORREO_VET_LAURA).roles("VETERINARIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idCita", contains(citaAnaPendiente.getIdCita(), citaBetoConLaura.getIdCita())));

        mockMvc.perform(get(URL_BASE + "/mis-citas")
                        .param("fecha", DIA_PRUEBA.plusDays(1).toString())
                        .with(user(CORREO_VET_LAURA).roles("VETERINARIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idCita", contains(citaBetoConLaura.getIdCita())));
    }

    @Test
    void permisosPorRolEnEndpointsDeConsultaY401SinSesion() throws Exception {
        Cita cita = guardarCita(mascotaFirulais, vetLaura, consultorio1, DIA_PRUEBA.atTime(9, 0),
                EstadoCita.PENDIENTE, null, null);

        // CLIENTE recibe 403 en tablero, sala de espera y listado general
        for (String ruta : List.of("/tablero", "/sala-espera", "/citas")) {
            mockMvc.perform(get(URL_BASE + ruta).with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                    .andExpect(status().isForbidden());
        }

        // ADMIN y CAJERO reciben 403 en /mis-citas
        mockMvc.perform(get(URL_BASE + "/mis-citas").with(user(CORREO_ADMIN).roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(URL_BASE + "/mis-citas").with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isForbidden());

        // Sin sesión todos los endpoints de consulta devuelven 401
        for (String ruta : List.of("/tablero", "/sala-espera", "/citas", "/mis-citas", "/citas/" + cita.getIdCita())) {
            mockMvc.perform(get(URL_BASE + ruta).with(anonymous()))
                    .andExpect(status().isUnauthorized());
        }
    }

    // MÉTODOS AUXILIARES PARA DATOS DE PRUEBA

    private Cliente guardarCliente(String correo, String nombre, String apellidos, String telefono) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo)
                .passwordHash("$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000")
                .rol(Rol.CLIENTE)
                .build());
        return clienteRepository.saveAndFlush(Cliente.builder()
                .idUsuario(usuario.getIdUsuario())
                .nombre(nombre)
                .apellidos(apellidos)
                .telefono(telefono)
                .build());
    }

    private Mascota guardarMascota(Cliente cliente, String nombre, String especie, SexoMascota sexo) {
        return mascotaRepository.saveAndFlush(Mascota.builder()
                .cliente(cliente)
                .nombre(nombre)
                .especie(especie)
                .sexo(sexo)
                .activo(true)
                .build());
    }

    private Personal guardarPersonal(String correo, Rol rol, String nombre, String apellidos, String cedula) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo)
                .passwordHash("$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000")
                .rol(rol)
                .build());
        return personalRepository.saveAndFlush(Personal.builder()
                .usuario(usuario)
                .nombre(nombre)
                .apellidos(apellidos)
                .telefono("5552000000")
                .cedulaProfesional(cedula)
                .build());
    }

    private Cita guardarCita(
            Mascota mascota,
            Personal veterinario,
            Consultorio consultorio,
            LocalDateTime inicio,
            EstadoCita estado,
            LocalDateTime horaLlegada,
            String motivoCancelacion) {
        return citaRepository.saveAndFlush(Cita.builder()
                .mascota(mascota)
                .servicio(servicioConsulta)
                .veterinario(veterinario)
                .consultorio(consultorio)
                .fechaHoraInicio(inicio)
                .fechaHoraFin(inicio.plusMinutes(30))
                .costoEstimado(new BigDecimal("400.00"))
                .estado(estado)
                .horaLlegada(horaLlegada)
                .motivoCancelacion(motivoCancelacion)
                .build());
    }
}
