package com.veterinaria.expediente.controller;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.agenda.repository.TipoConsultorioRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.caja.repository.OrdenCobroRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.expediente.repository.CarnetVacunacionRepository;
import com.veterinaria.expediente.repository.ConsultaSoapRepository;
import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.inventario.entity.TipoProducto;
import com.veterinaria.inventario.repository.InventarioProductoRepository;
import com.veterinaria.inventario.repository.MovimientoInventarioRepository;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integración de POST /api/consultas-soap contra PostgreSQL real: consulta completa y mínima,
// peso de la mascota, receta, carnet, descuento de inventario, orden de cobro, permisos y validaciones.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ConsultaSoapControllerTest {

    private static final String URL = "/api/consultas-soap";
    private static final String HASH = "$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000";
    private static final String CORREO_VET = "vet.soap.test@veterinaria.com";
    private static final String CORREO_OTRO_VET = "otrovet.soap.test@veterinaria.com";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;
    @Autowired private TipoConsultorioRepository tipoConsultorioRepository;
    @Autowired private CitaRepository citaRepository;
    @Autowired private InventarioProductoRepository productoRepository;
    @Autowired private MovimientoInventarioRepository movimientoRepository;
    @Autowired private ConsultaSoapRepository consultaRepository;
    @Autowired private CarnetVacunacionRepository carnetRepository;
    @Autowired private OrdenCobroRepository ordenRepository;

    private Personal vet;
    private Mascota mascota;
    private Servicio servicio;
    private Cita cita;
    private InventarioProducto medicamento; // MEDICAMENTO, stock 10, $100
    private InventarioProducto insumo;      // INSUMO_CLINICO, stock 5, $50
    private InventarioProducto tienda;      // TIENDA

    @BeforeEach
    void preparar() {
        vet = guardarPersonal(CORREO_VET, Rol.VETERINARIO);
        guardarPersonal(CORREO_OTRO_VET, Rol.VETERINARIO);
        Usuario usuarioCliente = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo("cliente.soap.test@correo.com").passwordHash(HASH).rol(Rol.CLIENTE).build());
        Cliente cliente = clienteRepository.saveAndFlush(Cliente.builder().idUsuario(usuarioCliente.getIdUsuario())
                .nombre("Ana").apellidos("Soap").telefono("5551000077").build());
        mascota = mascotaRepository.saveAndFlush(Mascota.builder().cliente(cliente).nombre("Firulais")
                .especie("Perro").sexo(SexoMascota.MACHO).pesoActualKg(new BigDecimal("10.00")).activo(true).build());

        Integer idTipo = tipoConsultorioRepository.findByNombreIgnoreCase("Consulta").orElseThrow().getIdTipoConsultorio();
        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        servicio = servicioRepository.saveAndFlush(Servicio.builder().categoria(categoria).idTipoConsultorio(idTipo)
                .nombre("Consulta SOAP Test").duracionMinutos(30).precioBase(new BigDecimal("400.00")).activo(true).build());

        cita = guardarCita(EstadoCita.EN_ATENCION);
        medicamento = guardarProducto("SOAP-MED", TipoProducto.MEDICAMENTO, 10, "100.00", true);
        insumo = guardarProducto("SOAP-INS", TipoProducto.INSUMO_CLINICO, 5, "50.00", true);
        tienda = guardarProducto("SOAP-TIE", TipoProducto.TIENDA, 5, "30.00", true);
    }

    @Test
    void elVeterinarioGuardaLaConsultaCompletaYSeDisparaTodo() throws Exception {
        String cuerpo = """
                {"idCita":%d,"motivoConsulta":"Vómito desde ayer","pesoKg":12.40,"temperaturaC":38.6,
                 "frecuenciaCardiaca":110,"frecuenciaRespiratoria":28,"diagnostico":"Gastroenteritis leve",
                 "observacionesPlan":"Dieta blanda",
                 "receta":{"medicamentosDosis":"Metronidazol 250 mg cada 12 h","indicaciones":"Con comida"},
                 "insumos":[{"idProducto":%d,"cantidad":2},{"idProducto":%d,"cantidad":1}],
                 "aplicaciones":[{"tipo":"VACUNA","nombreBiologico":"Rabia","lote":"L-1","fechaProximaDosis":"%s"}]}
                """.formatted(cita.getIdCita(), medicamento.getIdProducto(), insumo.getIdProducto(), LocalDate.now().plusYears(1));

        guardar(CORREO_VET, "VETERINARIO", cuerpo)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estadoCita").value("COMPLETADA"))
                .andExpect(jsonPath("$.pesoKg").value(12.40))
                .andExpect(jsonPath("$.receta.medicamentosDosis").value("Metronidazol 250 mg cada 12 h"))
                .andExpect(jsonPath("$.receta.archivoPdfUrl").value(nullValue()))
                .andExpect(jsonPath("$.insumos", hasSize(2)))
                .andExpect(jsonPath("$.aplicaciones", hasSize(1)))
                .andExpect(jsonPath("$.aplicaciones[0].nombreBiologico").value("Rabia"))
                // servicio 400 + 2 x 100 + 1 x 50 = 650, más 16 % de IVA = 754.00
                .andExpect(jsonPath("$.totalOrdenCobro").value(754.00))
                .andExpect(jsonPath("$.idOrdenCobro").isNumber());

        assertEquals(EstadoCita.COMPLETADA, citaRepository.findById(cita.getIdCita()).orElseThrow().getEstado());
        assertEquals(0, new BigDecimal("12.40").compareTo(mascotaRepository.findById(mascota.getIdMascota()).orElseThrow().getPesoActualKg()));
        assertEquals(8, productoRepository.findById(medicamento.getIdProducto()).orElseThrow().getStockActual());
        assertEquals(4, productoRepository.findById(insumo.getIdProducto()).orElseThrow().getStockActual());
        assertEquals(1, movimientoRepository.countByProductoIdProducto(medicamento.getIdProducto()));
        assertTrue(consultaRepository.existsByCitaIdCita(cita.getIdCita()));
        assertEquals(1, carnetRepository.findByMascotaIdMascotaOrderByFechaAplicacionDescIdCarnetDesc(mascota.getIdMascota()).size());
        assertTrue(ordenRepository.existsByCitaIdCitaAndEstadoNot(cita.getIdCita(), com.veterinaria.caja.entity.EstadoOrden.CANCELADA));
    }

    @Test
    void unaConsultaMinimaSoloCobraElServicioYNoTocaElPesoSiNoSeMide() throws Exception {
        guardar(CORREO_VET, "VETERINARIO", minimo(cita))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.receta").value(nullValue()))
                .andExpect(jsonPath("$.insumos", hasSize(0)))
                .andExpect(jsonPath("$.aplicaciones", hasSize(0)))
                .andExpect(jsonPath("$.totalOrdenCobro").value(464.00));

        assertEquals(0, new BigDecimal("10.00").compareTo(mascotaRepository.findById(mascota.getIdMascota()).orElseThrow().getPesoActualKg()));
    }

    @Test
    void elAdministradorTambienPuedeGuardarPeroNoOtroVeterinarioNiOtrosRoles() throws Exception {
        guardar(CORREO_OTRO_VET, "VETERINARIO", minimo(cita)).andExpect(status().isForbidden());
        guardar("caja@veterinaria.com", "CAJERO", minimo(cita)).andExpect(status().isForbidden());
        guardar("cliente.soap.test@correo.com", "CLIENTE", minimo(cita)).andExpect(status().isForbidden());
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(minimo(cita)).with(anonymous()))
                .andExpect(status().isUnauthorized());
        guardar("admin@veterinaria.com", "ADMIN", minimo(cita)).andExpect(status().isCreated());
    }

    @Test
    void soloSeGuardaLaConsultaDeUnaCitaEnAtencionYSoloUnaVez() throws Exception {
        for (EstadoCita estado : new EstadoCita[]{EstadoCita.PENDIENTE, EstadoCita.EN_SALA_ESPERA,
                EstadoCita.CANCELADA, EstadoCita.NO_SHOW}) {
            Cita otra = guardarCita(estado);
            guardar(CORREO_VET, "VETERINARIO", minimo(otra))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString(estado.name())));
        }
        guardar(CORREO_VET, "VETERINARIO", minimo(cita)).andExpect(status().isCreated());
        guardar(CORREO_VET, "VETERINARIO", minimo(cita)).andExpect(status().isConflict()); // ya quedó COMPLETADA
    }

    @Test
    void citaOProductoInexistentesDan404() throws Exception {
        guardar(CORREO_VET, "VETERINARIO", "{\"idCita\":999999,\"motivoConsulta\":\"x\",\"diagnostico\":\"y\"}")
                .andExpect(status().isNotFound());
        guardar(CORREO_VET, "VETERINARIO", conInsumo(cita, 999999, 1)).andExpect(status().isNotFound());
    }

    @Test
    void insumosInvalidosDan400() throws Exception {
        guardar(CORREO_VET, "VETERINARIO", conInsumo(cita, tienda.getIdProducto(), 1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("es de tienda")));
        InventarioProducto inactivo = guardarProducto("SOAP-OFF", TipoProducto.INSUMO_CLINICO, 5, "10.00", false);
        guardar(CORREO_VET, "VETERINARIO", conInsumo(cita, inactivo.getIdProducto(), 1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("inactivo")));
        String repetido = """
                {"idCita":%d,"motivoConsulta":"x","diagnostico":"y",
                 "insumos":[{"idProducto":%d,"cantidad":1},{"idProducto":%d,"cantidad":1}]}
                """.formatted(cita.getIdCita(), insumo.getIdProducto(), insumo.getIdProducto());
        guardar(CORREO_VET, "VETERINARIO", repetido)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("repetido")));
    }

    @Test
    void stockInsuficienteDa409() throws Exception {
        guardar(CORREO_VET, "VETERINARIO", conInsumo(cita, insumo.getIdProducto(), 6))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("Stock insuficiente")));
    }

    @Test
    void validacionesDeCamposYDeLaProximaDosis() throws Exception {
        guardar(CORREO_VET, "VETERINARIO", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.idCita").exists()).andExpect(jsonPath("$.errors.motivoConsulta").exists())
                .andExpect(jsonPath("$.errors.diagnostico").exists());
        guardar(CORREO_VET, "VETERINARIO", """
                {"idCita":%d,"motivoConsulta":"x","diagnostico":"y","pesoKg":0,"temperaturaC":60,
                 "frecuenciaCardiaca":0,"frecuenciaRespiratoria":500,
                 "receta":{"medicamentosDosis":""},"insumos":[{"idProducto":%d,"cantidad":0}]}
                """.formatted(cita.getIdCita(), insumo.getIdProducto()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.pesoKg").exists()).andExpect(jsonPath("$.errors.temperaturaC").exists())
                .andExpect(jsonPath("$.errors.frecuenciaCardiaca").exists()).andExpect(jsonPath("$.errors.frecuenciaRespiratoria").exists());
        guardar(CORREO_VET, "VETERINARIO", """
                {"idCita":%d,"motivoConsulta":"x","diagnostico":"y",
                 "aplicaciones":[{"tipo":"VACUNA","nombreBiologico":"Rabia","fechaProximaDosis":"%s"}]}
                """.formatted(cita.getIdCita(), LocalDate.now()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("posterior a hoy")));
    }

    // ----- Ayudas -----

    private ResultActions guardar(String correo, String rol, String cuerpo) throws Exception {
        return mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpo).with(user(correo).roles(rol)));
    }

    private String minimo(Cita c) {
        return "{\"idCita\":" + c.getIdCita() + ",\"motivoConsulta\":\"Revisión\",\"diagnostico\":\"Sano\"}";
    }

    private String conInsumo(Cita c, Integer idProducto, int cantidad) {
        return "{\"idCita\":" + c.getIdCita() + ",\"motivoConsulta\":\"x\",\"diagnostico\":\"y\",\"insumos\":[{\"idProducto\":"
                + idProducto + ",\"cantidad\":" + cantidad + "}]}";
    }

    private Cita guardarCita(EstadoCita estado) {
        LocalDateTime inicio = LocalDateTime.of(2031, 6, 10, 9, 0);
        return citaRepository.saveAndFlush(Cita.builder().mascota(mascota).servicio(servicio).veterinario(vet)
                .fechaHoraInicio(inicio).fechaHoraFin(inicio.plusMinutes(30)).costoEstimado(new BigDecimal("400.00"))
                .estado(estado).build());
    }

    private Personal guardarPersonal(String correo, Rol rol) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(rol).build());
        return personalRepository.saveAndFlush(Personal.builder().usuario(usuario).nombre("Prueba").apellidos("Soap")
                .telefono("5552000000").cedulaProfesional("CED-S-" + Math.abs(correo.hashCode())).build());
    }

    private InventarioProducto guardarProducto(String sku, TipoProducto tipo, int stock, String precio, boolean activo) {
        return productoRepository.saveAndFlush(InventarioProducto.builder().sku(sku).nombre("Producto " + sku)
                .tipo(tipo).unidadMedida("pieza").precioUnitario(new BigDecimal(precio)).stockActual(stock)
                .stockMinimo(1).activo(activo).build());
    }
}
