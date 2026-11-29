package com.veterinaria.caja.controller;

import com.jayway.jsonpath.JsonPath;
import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.caja.entity.EstadoOrden;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.inventario.entity.TipoProducto;
import com.veterinaria.inventario.repository.InventarioProductoRepository;
import com.veterinaria.personal.entity.Personal;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integracion MockMvc contra PostgreSQL real para creacion de ordenes (pre-cuenta y venta de tienda),
// gestion de detalles, snapshots historicos inmutables, filtros de consulta y matriz de seguridad por rol.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.caja.tasa-iva=0.16")
class CajaOrdenControllerTest {

    // Ruta base del controlador de caja
    private static final String URL_BASE = "/api/caja";

    // Dia futuro fijo para citas de prueba
    private static final LocalDate DIA_PRUEBA = LocalDate.of(2032, 7, 10);

    // Correos de los actores de prueba para simular autenticacion JWT por rol
    private static final String CORREO_ADMIN = "admin@veterinaria.com";
    private static final String CORREO_CAJERO = "cajero.orden.test@veterinaria.com";
    private static final String CORREO_VET = "vet.orden.test@veterinaria.com";
    private static final String CORREO_CLIENTE_ANA = "ana.orden.test@correo.com";
    private static final String CORREO_CLIENTE_BETO = "beto.orden.test@correo.com";

    @Autowired
    private MockMvc mockMvc;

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

    @Autowired
    private TarifaServicioRepository tarifaServicioRepository;

    @Autowired
    private InventarioProductoRepository inventarioProductoRepository;

    @Autowired
    private CitaRepository citaRepository;

    // Entidades base sembradas antes de cada prueba (rollback automatico al finalizar)
    private Cliente clienteAna;
    private Cliente clienteBeto;
    private Mascota mascotaFirulais;
    private Personal vetLaura;
    private Personal cajeroCarlos;
    private Servicio servicioTarifaDinamica;
    private TarifaServicio tarifaPerroMediano;
    private InventarioProducto productoTiendaActivo;
    private InventarioProducto productoTiendaExtra;
    private InventarioProducto productoTiendaInactivo;
    private InventarioProducto productoInsumoClinico;

    @BeforeEach
    void prepararEscenario() {
        cajeroCarlos = guardarPersonal(CORREO_CAJERO, Rol.CAJERO, "Carlos", "Mendez", null);
        vetLaura = guardarPersonal(CORREO_VET, Rol.VETERINARIO, "Laura", "Zamora", "CED-ORD-01");

        clienteAna = guardarCliente(CORREO_CLIENTE_ANA, "Ana", "Lopez", "5554000001");
        clienteBeto = guardarCliente(CORREO_CLIENTE_BETO, "Beto", "Perez", "5554000002");

        mascotaFirulais = mascotaRepository.saveAndFlush(Mascota.builder()
                .cliente(clienteAna)
                .nombre("Firulais")
                .especie("Perro")
                .raza("Labrador")
                .pesoActualKg(new BigDecimal("14.50"))
                .sexo(SexoMascota.MACHO)
                .esterilizado(true)
                .activo(true)
                .build());

        CategoriaServicio categoria = categoriaServicioRepository
                .findByNombreIgnoreCase("Consulta General")
                .orElseThrow();

        servicioTarifaDinamica = servicioRepository.saveAndFlush(Servicio.builder()
                .categoria(categoria)
                .nombre("Bano Terapeutico Caja")
                .duracionMinutos(45)
                .precioBase(new BigDecimal("300.00"))
                .activo(true)
                .build());

        tarifaPerroMediano = tarifaServicioRepository.saveAndFlush(TarifaServicio.builder()
                .servicio(servicioTarifaDinamica)
                .especie("Perro")
                .pesoMinKg(new BigDecimal("10.00"))
                .pesoMaxKg(new BigDecimal("20.00"))
                .precioCalculado(new BigDecimal("450.00"))
                .build());

        productoTiendaActivo = inventarioProductoRepository.saveAndFlush(InventarioProducto.builder()
                .sku("SKU-ORD-TIENDA-01")
                .nombre("Croquetas Premium 2kg")
                .tipo(TipoProducto.TIENDA)
                .unidadMedida("bolsa")
                .precioUnitario(new BigDecimal("250.00"))
                .stockActual(10)
                .stockMinimo(2)
                .activo(true)
                .build());

        productoTiendaExtra = inventarioProductoRepository.saveAndFlush(InventarioProducto.builder()
                .sku("SKU-ORD-TIENDA-02")
                .nombre("Shampoo Veterinario")
                .tipo(TipoProducto.TIENDA)
                .unidadMedida("frasco")
                .precioUnitario(new BigDecimal("150.00"))
                .stockActual(8)
                .stockMinimo(2)
                .activo(true)
                .build());

        productoTiendaInactivo = inventarioProductoRepository.saveAndFlush(InventarioProducto.builder()
                .sku("SKU-ORD-TIENDA-INACT")
                .nombre("Collar Descontinuado")
                .tipo(TipoProducto.TIENDA)
                .unidadMedida("pieza")
                .precioUnitario(new BigDecimal("120.00"))
                .stockActual(5)
                .stockMinimo(1)
                .activo(false)
                .build());

        productoInsumoClinico = inventarioProductoRepository.saveAndFlush(InventarioProducto.builder()
                .sku("SKU-ORD-INSUMO-01")
                .nombre("Jeringa 5ml")
                .tipo(TipoProducto.INSUMO_CLINICO)
                .unidadMedida("pieza")
                .precioUnitario(new BigDecimal("25.00"))
                .stockActual(40)
                .stockMinimo(5)
                .activo(true)
                .build());
    }

    // Verifica creacion de pre-cuenta con tarifa dinamica + insumo clinico e inmutabilidad de snapshots al cambiar catalogo.
    @Test
    void crearPreCuentaUsaTarifaDinamicaYCongelaSnapshotsFrenteACambiosDeCatalogo() throws Exception {
        Cita cita = guardarCita(EstadoCita.COMPLETADA);

        String body = """
                {
                  "idCita": %d,
                  "items": [
                    { "tipoItem": "SERVICIO", "idServicio": %d, "cantidad": 1 },
                    { "tipoItem": "INSUMO_CLINICO", "idProducto": %d, "cantidad": 2 }
                  ]
                }
                """.formatted(cita.getIdCita(), servicioTarifaDinamica.getIdServicio(), productoInsumoClinico.getIdProducto());

        String respuesta = mockMvc.perform(post(URL_BASE + "/ordenes/pre-cuenta")
                        .with(user(CORREO_VET).roles("VETERINARIO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_COBRO"))
                .andExpect(jsonPath("$.idCita").value(cita.getIdCita()))
                .andExpect(jsonPath("$.idCliente").value(clienteAna.getIdCliente()))
                .andExpect(jsonPath("$.idVeterinario").value(vetLaura.getIdPersonal()))
                .andExpect(jsonPath("$.idCajero").value(nullValue()))
                .andExpect(jsonPath("$.subtotal").value(500.00))
                .andExpect(jsonPath("$.impuestos").value(80.00))
                .andExpect(jsonPath("$.total").value(580.00))
                .andExpect(jsonPath("$.totalPagado").value(0.00))
                .andExpect(jsonPath("$.saldoPendiente").value(580.00))
                .andExpect(jsonPath("$.detalles", hasSize(2)))
                .andExpect(jsonPath("$.detalles[0].descripcionSnapshot").value("Bano Terapeutico Caja"))
                .andExpect(jsonPath("$.detalles[0].precioUnitarioSnapshot").value(450.00))
                .andExpect(jsonPath("$.detalles[1].descripcionSnapshot").value("Jeringa 5ml"))
                .andExpect(jsonPath("$.detalles[1].precioUnitarioSnapshot").value(25.00))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Integer idOrden = JsonPath.read(respuesta, "$.idOrden");

        // Modifica catalogo posterior a la emision para verificar que los snapshots de la orden no se alteran
        servicioTarifaDinamica.setNombre("Servicio Renombrado");
        servicioTarifaDinamica.setPrecioBase(new BigDecimal("999.00"));
        servicioRepository.saveAndFlush(servicioTarifaDinamica);

        tarifaPerroMediano.setPrecioCalculado(new BigDecimal("999.00"));
        tarifaServicioRepository.saveAndFlush(tarifaPerroMediano);

        productoInsumoClinico.setNombre("Insumo Renombrado");
        productoInsumoClinico.setPrecioUnitario(new BigDecimal("199.00"));
        inventarioProductoRepository.saveAndFlush(productoInsumoClinico);

        mockMvc.perform(get(URL_BASE + "/ordenes/{id}", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(500.00))
                .andExpect(jsonPath("$.impuestos").value(80.00))
                .andExpect(jsonPath("$.total").value(580.00))
                .andExpect(jsonPath("$.detalles[0].descripcionSnapshot").value("Bano Terapeutico Caja"))
                .andExpect(jsonPath("$.detalles[0].precioUnitarioSnapshot").value(450.00))
                .andExpect(jsonPath("$.detalles[1].descripcionSnapshot").value("Jeringa 5ml"))
                .andExpect(jsonPath("$.detalles[1].precioUnitarioSnapshot").value(25.00));
    }

    // Verifica rechazo de pre-cuenta duplicada activa para la misma cita (409) y rechazo por cita en estado invalido (409).
    @Test
    void rechazaPreCuentaDuplicadaOCitaEnEstadoInvalido() throws Exception {
        Cita citaEnAtencion = guardarCita(EstadoCita.EN_ATENCION);
        String bodyValido = """
                {
                  "idCita": %d,
                  "items": [
                    { "tipoItem": "SERVICIO", "idServicio": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(citaEnAtencion.getIdCita(), servicioTarifaDinamica.getIdServicio());

        mockMvc.perform(post(URL_BASE + "/ordenes/pre-cuenta")
                        .with(user(CORREO_VET).roles("VETERINARIO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyValido))
                .andExpect(status().isCreated());

        // Segundo intento para la misma cita debe devolver 409 Conflict
        mockMvc.perform(post(URL_BASE + "/ordenes/pre-cuenta")
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyValido))
                .andExpect(status().isConflict());

        // Cita en estado PENDIENTE no puede generar pre-cuenta (409 Conflict)
        Cita citaPendiente = guardarCita(EstadoCita.PENDIENTE);
        String bodyCitaPendiente = """
                {
                  "idCita": %d,
                  "items": [
                    { "tipoItem": "SERVICIO", "idServicio": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(citaPendiente.getIdCita(), servicioTarifaDinamica.getIdServicio());

        mockMvc.perform(post(URL_BASE + "/ordenes/pre-cuenta")
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyCitaPendiente))
                .andExpect(status().isConflict());
    }

    // Verifica venta directa de tienda (idCita = null, sin descontar stock aun), rechazo por inactivo (400) y stock insuficiente (409).
    @Test
    void crearOrdenTiendaValidaProductoActivoYStockSinDescontarAun() throws Exception {
        String bodyExitoso = """
                {
                  "idCliente": %d,
                  "items": [
                    { "idProducto": %d, "cantidad": 2 }
                  ]
                }
                """.formatted(clienteAna.getIdCliente(), productoTiendaActivo.getIdProducto());

        mockMvc.perform(post(URL_BASE + "/ordenes")
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyExitoso))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_COBRO"))
                .andExpect(jsonPath("$.idCita").value(nullValue()))
                .andExpect(jsonPath("$.idVeterinario").value(nullValue()))
                .andExpect(jsonPath("$.idCajero").value(cajeroCarlos.getIdPersonal()))
                .andExpect(jsonPath("$.subtotal").value(500.00))
                .andExpect(jsonPath("$.impuestos").value(80.00))
                .andExpect(jsonPath("$.total").value(580.00));

        // El stock todavia no se descuenta hasta que la orden se liquide
        InventarioProducto productoBD = inventarioProductoRepository
                .findById(productoTiendaActivo.getIdProducto())
                .orElseThrow();
        assertThat(productoBD.getStockActual()).isEqualTo(10);

        // Producto inactivo -> 400 Bad Request
        String bodyInactivo = """
                {
                  "idCliente": %d,
                  "items": [
                    { "idProducto": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(clienteAna.getIdCliente(), productoTiendaInactivo.getIdProducto());

        mockMvc.perform(post(URL_BASE + "/ordenes")
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyInactivo))
                .andExpect(status().isBadRequest());

        // Stock insuficiente (stock = 10, se piden 7 + 5 = 12 en dos renglones) -> 409 Conflict
        String bodySinStock = """
                {
                  "idCliente": %d,
                  "items": [
                    { "idProducto": %d, "cantidad": 7 },
                    { "idProducto": %d, "cantidad": 5 }
                  ]
                }
                """.formatted(
                clienteAna.getIdCliente(),
                productoTiendaActivo.getIdProducto(),
                productoTiendaActivo.getIdProducto()
        );

        mockMvc.perform(post(URL_BASE + "/ordenes")
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodySinStock))
                .andExpect(status().isConflict());
    }

    // Verifica agregar y eliminar detalles recalculando subtotal/IVA/total y el rechazo al intentar dejar la orden vacia (400).
    @Test
    void agregarYEliminarDetallesRecalculaTotalesEImpideDejarOrdenVacia() throws Exception {
        String bodyOrden = """
                {
                  "idCliente": %d,
                  "items": [
                    { "idProducto": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(clienteAna.getIdCliente(), productoTiendaActivo.getIdProducto());

        String respuestaCreacion = mockMvc.perform(post(URL_BASE + "/ordenes")
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyOrden))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtotal").value(250.00))
                .andExpect(jsonPath("$.impuestos").value(40.00))
                .andExpect(jsonPath("$.total").value(290.00))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Integer idOrden = JsonPath.read(respuestaCreacion, "$.idOrden");
        Integer idPrimerDetalle = JsonPath.read(respuestaCreacion, "$.detalles[0].idDetalle");

        // Agrega un segundo producto de tienda (150.00) -> subtotal 400.00, impuestos 64.00, total 464.00
        String bodyDetalle = """
                {
                  "tipoItem": "PRODUCTO_TIENDA",
                  "idProducto": %d,
                  "cantidad": 1
                }
                """.formatted(productoTiendaExtra.getIdProducto());

        String respuestaAgregado = mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/detalles", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyDetalle))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detalles", hasSize(2)))
                .andExpect(jsonPath("$.subtotal").value(400.00))
                .andExpect(jsonPath("$.impuestos").value(64.00))
                .andExpect(jsonPath("$.total").value(464.00))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Integer idSegundoDetalle = JsonPath.read(respuestaAgregado, "$.detalles[1].idDetalle");

        // Elimina el segundo detalle -> regresa a 250.00 / 40.00 / 290.00
        mockMvc.perform(delete(URL_BASE + "/ordenes/{idOrden}/detalles/{idDetalle}", idOrden, idSegundoDetalle)
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detalles", hasSize(1)))
                .andExpect(jsonPath("$.subtotal").value(250.00))
                .andExpect(jsonPath("$.impuestos").value(40.00))
                .andExpect(jsonPath("$.total").value(290.00));

        // Intentar eliminar el unico detalle restante -> 400 Bad Request
        mockMvc.perform(delete(URL_BASE + "/ordenes/{idOrden}/detalles/{idDetalle}", idOrden, idPrimerDetalle)
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isBadRequest());
    }

    // Verifica consultas (/ordenes, /pendientes, /mis-ordenes, /ordenes/{id}), rango invalido (400), aislamiento (403) y roles (401/403).
    @Test
    void consultasPorRolAislamientoEntreClientesYMatrizDePermisos() throws Exception {
        Integer idOrdenAna = crearOrdenTiendaViaHttp(clienteAna.getIdCliente());
        Integer idOrdenBeto = crearOrdenTiendaViaHttp(clienteBeto.getIdCliente());

        // GET /ordenes filtrado por cliente y estado para CAJERO
        mockMvc.perform(get(URL_BASE + "/ordenes")
                        .param("idCliente", String.valueOf(clienteAna.getIdCliente()))
                        .param("estado", EstadoOrden.PENDIENTE_COBRO.name())
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idOrden", hasItem(idOrdenAna)))
                .andExpect(jsonPath("$[*].idOrden", not(hasItem(idOrdenBeto))));

        // Rango de fechas invalido (desde > hasta) -> 400 Bad Request
        mockMvc.perform(get(URL_BASE + "/ordenes")
                        .param("desde", "2026-12-31")
                        .param("hasta", "2026-12-01")
                        .with(user(CORREO_ADMIN).roles("ADMIN")))
                .andExpect(status().isBadRequest());

        // GET /ordenes/pendientes incluye las ordenes abiertas
        mockMvc.perform(get(URL_BASE + "/ordenes/pendientes")
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idOrden", hasItem(idOrdenAna)))
                .andExpect(jsonPath("$[*].idOrden", hasItem(idOrdenBeto)));

        // GET /mis-ordenes para Ana solo devuelve la orden de Ana
        mockMvc.perform(get(URL_BASE + "/mis-ordenes")
                        .with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idOrden", hasItem(idOrdenAna)))
                .andExpect(jsonPath("$[*].idOrden", not(hasItem(idOrdenBeto))));

        // GET /ordenes/{id} permite al dueno (200) y bloquea a otro cliente (403)
        mockMvc.perform(get(URL_BASE + "/ordenes/{id}", idOrdenAna)
                        .with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idOrden").value(idOrdenAna));

        mockMvc.perform(get(URL_BASE + "/ordenes/{id}", idOrdenAna)
                        .with(user(CORREO_CLIENTE_BETO).roles("CLIENTE")))
                .andExpect(status().isForbidden());

        // Matriz de seguridad: sin token (401), CLIENTE/VETERINARIO en rutas de caja (403), CAJERO en /mis-ordenes (403)
        mockMvc.perform(get(URL_BASE + "/ordenes").with(anonymous()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(URL_BASE + "/ordenes")
                        .with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(URL_BASE + "/ordenes/pendientes")
                        .with(user(CORREO_VET).roles("VETERINARIO")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(URL_BASE + "/mis-ordenes")
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isForbidden());
    }

    // METODOS AUXILIARES DE PREPARACION DE ESCENARIOS

    // Crea una orden de tienda simple mediante MockMvc y retorna su idOrden generado.
    private Integer crearOrdenTiendaViaHttp(Integer idCliente) throws Exception {
        String body = """
                {
                  "idCliente": %d,
                  "items": [
                    { "idProducto": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(idCliente, productoTiendaActivo.getIdProducto());

        String json = mockMvc.perform(post(URL_BASE + "/ordenes")
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.read(json, "$.idOrden");
    }

    // Guarda una cita en el estado solicitado para probar pre-cuentas desde consulta.
    private Cita guardarCita(EstadoCita estado) {
        return citaRepository.saveAndFlush(Cita.builder()
                .mascota(mascotaFirulais)
                .servicio(servicioTarifaDinamica)
                .veterinario(vetLaura)
                .fechaHoraInicio(DIA_PRUEBA.atTime(10, 0))
                .fechaHoraFin(DIA_PRUEBA.atTime(10, 45))
                .costoEstimado(new BigDecimal("450.00"))
                .estado(estado)
                .build());
    }

    // Crea y persiste un usuario CLIENTE con su perfil asociado en CLIENTES.
    private Cliente guardarCliente(String correo, String nombre, String apellidos, String telefono) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo)
                .passwordHash("$2a$10$hashDePruebaParaTestsCajaOrden123456789012345678901234")
                .rol(Rol.CLIENTE)
                .activo(true)
                .build());

        return clienteRepository.saveAndFlush(Cliente.builder()
                .idUsuario(usuario.getIdUsuario())
                .nombre(nombre)
                .apellidos(apellidos)
                .telefono(telefono)
                .direccion("Calle Central 100")
                .build());
    }

    // Crea y persiste un usuario empleado (CAJERO o VETERINARIO) y su perfil en PERSONAL.
    private Personal guardarPersonal(String correo, Rol rol, String nombre, String apellidos, String cedula) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo)
                .passwordHash("$2a$10$hashDePruebaParaTestsCajaOrden123456789012345678901234")
                .rol(rol)
                .activo(true)
                .build());

        return personalRepository.saveAndFlush(Personal.builder()
                .usuario(usuario)
                .nombre(nombre)
                .apellidos(apellidos)
                .telefono("5554009999")
                .cedulaProfesional(cedula)
                .build());
    }
}
