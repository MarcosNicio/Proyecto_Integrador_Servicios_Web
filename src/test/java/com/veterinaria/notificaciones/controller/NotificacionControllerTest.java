package com.veterinaria.notificaciones.controller;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.agenda.repository.TipoConsultorioRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.expediente.entity.CarnetVacunacion;
import com.veterinaria.expediente.entity.TipoAplicacion;
import com.veterinaria.expediente.repository.CarnetVacunacionRepository;
import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.inventario.entity.TipoProducto;
import com.veterinaria.inventario.repository.InventarioProductoRepository;
import com.veterinaria.notificaciones.repository.NotificacionRepository;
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
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integración del módulo de notificaciones contra PostgreSQL real: avisos automáticos al agendar,
// reagendar y cobrar, recordatorios de 24 h y alertas de vacunas (idempotentes), programar y despachar la cola,
// bandeja del usuario, bitácora del admin, clientes sin cuenta y permisos por rol.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotificacionControllerTest {

    private static final String URL = "/api/notificaciones";
    private static final LocalDate MARTES = LocalDate.of(2031, 6, 10); // dia_semana = 2
    private static final String HASH = "$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000";
    private static final String CORREO_ANA = "ana.notif.test@correo.com";
    private static final String CORREO_BETO = "beto.notif.test@correo.com";
    private static final String CORREO_CAJA = "caja.notif.test@veterinaria.com";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private HorarioPersonalRepository horarioPersonalRepository;
    @Autowired private TipoConsultorioRepository tipoConsultorioRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;
    @Autowired private CitaRepository citaRepository;
    @Autowired private CarnetVacunacionRepository carnetRepository;
    @Autowired private InventarioProductoRepository productoRepository;
    @Autowired private NotificacionRepository notificacionRepository;

    private Usuario usuarioAna;
    private Usuario usuarioBeto;
    private Cliente clienteAna;
    private Mascota firulais;
    private Mascota michi;
    private Personal vet;
    private Servicio servicio;

    @BeforeEach
    void preparar() {
        vet = guardarPersonal("vet.notif.test@veterinaria.com", Rol.VETERINARIO);
        guardarPersonal(CORREO_CAJA, Rol.CAJERO);
        horarioPersonalRepository.saveAndFlush(HorarioPersonal.builder().personal(vet).diaSemana(2)
                .horaInicio(LocalTime.of(9, 0)).horaFin(LocalTime.of(12, 0)).build());
        usuarioAna = guardarUsuario(CORREO_ANA, Rol.CLIENTE);
        usuarioBeto = guardarUsuario(CORREO_BETO, Rol.CLIENTE);
        clienteAna = guardarCliente(usuarioAna.getIdUsuario(), "Ana");
        Cliente beto = guardarCliente(usuarioBeto.getIdUsuario(), "Beto");
        firulais = guardarMascota(clienteAna, "Firulais");
        michi = guardarMascota(beto, "Michi");
        Integer idTipo = tipoConsultorioRepository.findByNombreIgnoreCase("Consulta").orElseThrow().getIdTipoConsultorio();
        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        servicio = servicioRepository.saveAndFlush(Servicio.builder().categoria(categoria).idTipoConsultorio(idTipo)
                .nombre("Consulta Notif Test").duracionMinutos(30).precioBase(new BigDecimal("400.00")).activo(true).build());
    }

    @Test
    void agendarYReagendarAvisanAlClienteEnLaBandejaYPorCorreo() throws Exception {
        String respuesta = mockMvc.perform(post("/api/citas").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoCita(firulais, MARTES.atTime(9, 0)))
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int idCita = com.jayway.jsonpath.JsonPath.read(respuesta, "$.idCita");

        misNotificaciones(CORREO_ANA, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].tipo").value("CONFIRMACION_CITA"))
                .andExpect(jsonPath("$[0].canal").value("IN_APP"))
                .andExpect(jsonPath("$[0].categoria").value("CITAS"))
                .andExpect(jsonPath("$[0].estado").value("ENVIADA"))
                .andExpect(jsonPath("$[0].mensaje").value(containsString("Firulais")));
        // el correo queda en la bitácora del admin (modo simulado: ENVIADA)
        bitacora("idUsuario=" + usuarioAna.getIdUsuario() + "&canal=EMAIL")
                .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].estado").value("ENVIADA"));

        mockMvc.perform(put("/api/citas/" + idCita + "/reagendar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fechaHoraInicio\":\"" + MARTES.atTime(10, 0) + "\"}")
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isOk());
        misNotificaciones(CORREO_ANA, "").andExpect(jsonPath("$", hasSize(2)));
        // el otro cliente no ve nada
        misNotificaciones(CORREO_BETO, "").andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void unClienteSinCuentaWebSeAgendaSinAvisos() throws Exception {
        Cliente sinCuenta = guardarCliente(null, "Sin Cuenta");
        Mascota mascotaSinCuenta = guardarMascota(sinCuenta, "Rex");
        long antes = notificacionRepository.count();

        mockMvc.perform(post("/api/citas").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoCita(mascotaSinCuenta, MARTES.atTime(9, 0)))
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isCreated());

        assertEquals(antes, notificacionRepository.count());
    }

    @Test
    void laBandejaFiltraPorTipoYCategoria() throws Exception {
        programar(usuarioAna, "CONFIRMACION_CITA", "IN_APP", "Cita confirmada").andExpect(status().isCreated());
        programar(usuarioAna, "ALERTA_VACUNA", "IN_APP", "Vacuna próxima").andExpect(status().isCreated());
        programar(usuarioAna, "RECIBO_PAGO", "IN_APP", "Recibo listo").andExpect(status().isCreated());

        misNotificaciones(CORREO_ANA, "").andExpect(jsonPath("$", hasSize(3)));
        misNotificaciones(CORREO_ANA, "?tipo=ALERTA_VACUNA").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].categoria").value("VACUNAS"));
        misNotificaciones(CORREO_ANA, "?categoria=PAGOS").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].tipo").value("RECIBO_PAGO"));
        misNotificaciones(CORREO_ANA, "?categoria=CITAS").andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void programarEnElFuturoQuedaPendienteYLaColaDespachaLasVencidas() throws Exception {
        // sin fecha: se emite de inmediato
        programar(usuarioAna, "RECIBO_PAGO", "IN_APP", "Inmediata")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value("ENVIADA"));

        // con fecha futura: queda en cola PENDIENTE y no se ve en la bandeja
        String futura = LocalDateTime.now().plusDays(2).withNano(0).toString();
        mockMvc.perform(post(URL + "/programar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idUsuario\":" + usuarioAna.getIdUsuario() + ",\"tipo\":\"ALERTA_VACUNA\",\"canal\":\"IN_APP\","
                                + "\"mensaje\":\"En cola\",\"fechaProgramada\":\"" + futura + "\"}")
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.estado").value("PENDIENTE"));
        misNotificaciones(CORREO_ANA, "").andExpect(jsonPath("$", hasSize(1)));

        // una pendiente cuya hora ya llegó la despacha la cola; la futura sigue esperando
        notificacionRepository.saveAndFlush(com.veterinaria.notificaciones.entity.Notificacion.builder()
                .usuario(usuarioAna).tipo(com.veterinaria.notificaciones.entity.TipoNotificacion.RECIBO_PAGO)
                .canal(com.veterinaria.notificaciones.entity.CanalNotificacion.IN_APP).mensaje("Vencida")
                .estado(com.veterinaria.notificaciones.entity.EstadoNotificacion.PENDIENTE)
                .fechaProgramada(LocalDateTime.now().minusMinutes(5)).build());
        mockMvc.perform(post(URL + "/ejecutar-recordatorios").with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.notificacionesColaProcesadas").isNumber());
        misNotificaciones(CORREO_ANA, "").andExpect(jsonPath("$", hasSize(2)));
        bitacora("idUsuario=" + usuarioAna.getIdUsuario() + "&estado=PENDIENTE").andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void elRecordatorioDe24HseGeneraUnaSolaVezYSoloParaCitasPendientesEnLaVentana() throws Exception {
        citaDirecta(firulais, LocalDateTime.now().plusHours(12).withSecond(0).withNano(0), EstadoCita.PENDIENTE);
        citaDirecta(michi, LocalDateTime.now().plusHours(13).withSecond(0).withNano(0), EstadoCita.CANCELADA);
        citaDirecta(firulais, LocalDateTime.now().plusHours(40).withSecond(0).withNano(0), EstadoCita.PENDIENTE);

        ejecutarRecordatorios();
        bitacora("idUsuario=" + usuarioAna.getIdUsuario() + "&tipo=RECORDATORIO_24H").andExpect(jsonPath("$", hasSize(2))); // IN_APP + EMAIL
        bitacora("idUsuario=" + usuarioBeto.getIdUsuario() + "&tipo=RECORDATORIO_24H").andExpect(jsonPath("$", hasSize(0)));

        ejecutarRecordatorios(); // idempotente: no duplica
        bitacora("idUsuario=" + usuarioAna.getIdUsuario() + "&tipo=RECORDATORIO_24H").andExpect(jsonPath("$", hasSize(2)));
        misNotificaciones(CORREO_ANA, "?tipo=RECORDATORIO_24H").andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void laAlertaDeVacunaSoloSaleParaLaUltimaDosisDeCadaBiologicoYNoSeDuplica() throws Exception {
        // Rabia: dosis vieja con refuerzo ya aplicado (no debe alertar) y Moquillo con próxima dosis en 3 días (sí)
        carnet(firulais, "Rabia", LocalDate.now().minusDays(360), LocalDate.now().plusDays(3));
        carnet(firulais, "Rabia", LocalDate.now().minusDays(1), LocalDate.now().plusDays(364));
        carnet(firulais, "Moquillo", LocalDate.now().minusDays(300), LocalDate.now().plusDays(3));

        ejecutarRecordatorios();
        bitacora("idUsuario=" + usuarioAna.getIdUsuario() + "&tipo=ALERTA_VACUNA&canal=IN_APP").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].mensaje").value(containsString("Moquillo")));

        ejecutarRecordatorios();
        bitacora("idUsuario=" + usuarioAna.getIdUsuario() + "&tipo=ALERTA_VACUNA").andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void liquidarUnaOrdenAvisaDelReciboSoloAlCompletarElPago() throws Exception {
        InventarioProducto producto = productoRepository.saveAndFlush(InventarioProducto.builder().sku("NOTIF-TIE")
                .nombre("Shampoo Notif").tipo(TipoProducto.TIENDA).unidadMedida("pieza")
                .precioUnitario(new BigDecimal("100.00")).stockActual(5).stockMinimo(1).activo(true).build());
        String orden = mockMvc.perform(post("/api/caja/ordenes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idCliente\":" + clienteAna.getIdCliente() + ",\"items\":[{\"idProducto\":"
                                + producto.getIdProducto() + ",\"cantidad\":1}]}")
                        .with(user(CORREO_CAJA).roles("CAJERO")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int idOrden = com.jayway.jsonpath.JsonPath.read(orden, "$.idOrden");

        // abono parcial: todavía no hay recibo
        cobrar(idOrden, "50.00").andExpect(status().isOk());
        misNotificaciones(CORREO_ANA, "?tipo=RECIBO_PAGO").andExpect(jsonPath("$", hasSize(0)));
        // al completar el total (100 + 16 % de IVA = 116) llega el recibo
        cobrar(idOrden, "66.00").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("PAGADA"));
        misNotificaciones(CORREO_ANA, "?tipo=RECIBO_PAGO").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].categoria").value("PAGOS"));
    }

    @Test
    void permisosYValidaciones() throws Exception {
        for (String rol : new String[]{"CLIENTE", "CAJERO", "VETERINARIO"}) {
            mockMvc.perform(get(URL).with(user("x@correo.com").roles(rol))).andExpect(status().isForbidden());
            mockMvc.perform(post(URL + "/ejecutar-recordatorios").with(user("x@correo.com").roles(rol))).andExpect(status().isForbidden());
            mockMvc.perform(post(URL + "/programar").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"idUsuario\":1,\"tipo\":\"RECIBO_PAGO\",\"canal\":\"IN_APP\",\"mensaje\":\"x\"}")
                    .with(user("x@correo.com").roles(rol))).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(URL + "/mis-notificaciones").with(anonymous())).andExpect(status().isUnauthorized());
        mockMvc.perform(get(URL).with(anonymous())).andExpect(status().isUnauthorized());

        mockMvc.perform(post(URL + "/programar").contentType(MediaType.APPLICATION_JSON).content("{}")
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.idUsuario").exists())
                .andExpect(jsonPath("$.errors.tipo").exists()).andExpect(jsonPath("$.errors.canal").exists());
        mockMvc.perform(post(URL + "/programar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idUsuario\":999999,\"tipo\":\"RECIBO_PAGO\",\"canal\":\"IN_APP\",\"mensaje\":\"x\"}")
                        .with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    // ----- Ayudas -----

    private ResultActions misNotificaciones(String correo, String consulta) throws Exception {
        return mockMvc.perform(get(URL + "/mis-notificaciones" + consulta).with(user(correo).roles("CLIENTE")));
    }

    private ResultActions bitacora(String consulta) throws Exception {
        return mockMvc.perform(get(URL + "?" + consulta).with(user("admin@veterinaria.com").roles("ADMIN")));
    }

    private ResultActions programar(Usuario u, String tipo, String canal, String mensaje) throws Exception {
        return mockMvc.perform(post(URL + "/programar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idUsuario\":" + u.getIdUsuario() + ",\"tipo\":\"" + tipo + "\",\"canal\":\"" + canal
                        + "\",\"mensaje\":\"" + mensaje + "\"}").with(user("admin@veterinaria.com").roles("ADMIN")));
    }

    private void ejecutarRecordatorios() throws Exception {
        mockMvc.perform(post(URL + "/ejecutar-recordatorios").with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    private ResultActions cobrar(int idOrden, String monto) throws Exception {
        return mockMvc.perform(post("/api/caja/ordenes/" + idOrden + "/cobrar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"pagos\":[{\"metodoPago\":\"EFECTIVO\",\"monto\":" + monto + "}]}")
                .with(user(CORREO_CAJA).roles("CAJERO")));
    }

    private String cuerpoCita(Mascota m, LocalDateTime inicio) {
        return "{\"idMascota\":" + m.getIdMascota() + ",\"idServicio\":" + servicio.getIdServicio()
                + ",\"idVeterinario\":" + vet.getIdPersonal() + ",\"fechaHoraInicio\":\"" + inicio + "\"}";
    }

    private void citaDirecta(Mascota m, LocalDateTime inicio, EstadoCita estado) {
        citaRepository.saveAndFlush(Cita.builder().mascota(m).servicio(servicio).veterinario(vet)
                .fechaHoraInicio(inicio).fechaHoraFin(inicio.plusMinutes(30)).costoEstimado(new BigDecimal("400.00"))
                .estado(estado).build());
    }

    private void carnet(Mascota m, String biologico, LocalDate aplicacion, LocalDate proxima) {
        carnetRepository.saveAndFlush(CarnetVacunacion.builder().mascota(m).tipo(TipoAplicacion.VACUNA)
                .nombreBiologico(biologico).fechaAplicacion(aplicacion).fechaProximaDosis(proxima).build());
    }

    private Usuario guardarUsuario(String correo, Rol rol) {
        return usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(rol).build());
    }

    private Personal guardarPersonal(String correo, Rol rol) {
        Usuario usuario = guardarUsuario(correo, rol);
        return personalRepository.saveAndFlush(Personal.builder().usuario(usuario).nombre("Prueba").apellidos("Notif")
                .telefono("5552000000").cedulaProfesional(rol == Rol.VETERINARIO ? "CED-N-" + Math.abs(correo.hashCode()) : null).build());
    }

    private Cliente guardarCliente(Integer idUsuario, String nombre) {
        return clienteRepository.saveAndFlush(Cliente.builder().idUsuario(idUsuario).nombre(nombre).apellidos("Prueba")
                .telefono("5551" + Math.abs((nombre + idUsuario).hashCode() % 1000000)).build());
    }

    private Mascota guardarMascota(Cliente c, String nombre) {
        return mascotaRepository.saveAndFlush(Mascota.builder().cliente(c).nombre(nombre).especie("Perro")
                .sexo(SexoMascota.MACHO).activo(true).build());
    }
}
