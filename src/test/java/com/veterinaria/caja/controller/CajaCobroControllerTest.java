package com.veterinaria.caja.controller;

import com.jayway.jsonpath.JsonPath;
import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.inventario.entity.MovimientoInventario;
import com.veterinaria.inventario.entity.TipoMovimiento;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integracion MockMvc contra PostgreSQL real para cobros simples y mixtos,
// abonos parciales, prevencion de sobrepago y doble descuento de inventario (INSUMO_CLINICO vs PRODUCTO_TIENDA),
// emision de recibos, corte diario de caja y cancelacion con reemision por cita.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "app.caja.tasa-iva=0.16")
class CajaCobroControllerTest {

    // Ruta base del controlador de caja
    private static final String URL_BASE = "/api/caja";

    // Fecha futura fija para citas y verificacion de resumen diario vacio
    private static final LocalDate DIA_FUTURO = LocalDate.of(2033, 8, 15);

    // Correos de prueba por rol
    private static final String CORREO_CAJERO = "cajero.cobro.test@veterinaria.com";
    private static final String CORREO_VET = "vet.cobro.test@veterinaria.com";
    private static final String CORREO_CLIENTE_ANA = "ana.cobro.test@correo.com";
    private static final String CORREO_CLIENTE_BETO = "beto.cobro.test@correo.com";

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
    private InventarioProductoRepository inventarioProductoRepository;

    @Autowired
    private MovimientoInventarioRepository movimientoInventarioRepository;

    @Autowired
    private CitaRepository citaRepository;

    // Datos base preparados antes de cada prueba
    private Cliente clienteAna;
    private Mascota mascotaFirulais;
    private Personal vetLaura;
    private Personal cajeroCarlos;
    private Servicio servicioConsulta;
    private InventarioProducto productoTienda;
    private InventarioProducto productoInsumo;

    @BeforeEach
    void prepararEscenario() {
        cajeroCarlos = guardarPersonal(CORREO_CAJERO, Rol.CAJERO, "Carlos", "Mendez", null);
        vetLaura = guardarPersonal(CORREO_VET, Rol.VETERINARIO, "Laura", "Zamora", "CED-COB-01");

        clienteAna = guardarCliente(CORREO_CLIENTE_ANA, "Ana", "Lopez", "5555000001");
        guardarCliente(CORREO_CLIENTE_BETO, "Beto", "Perez", "5555000002");

        mascotaFirulais = mascotaRepository.saveAndFlush(Mascota.builder()
                .cliente(clienteAna)
                .nombre("Firulais")
                .especie("Perro")
                .raza("Beagle")
                .pesoActualKg(new BigDecimal("11.00"))
                .sexo(SexoMascota.MACHO)
                .esterilizado(true)
                .activo(true)
                .build());

        CategoriaServicio categoria = categoriaServicioRepository
                .findByNombreIgnoreCase("Consulta General")
                .orElseThrow();

        servicioConsulta = servicioRepository.saveAndFlush(Servicio.builder()
                .categoria(categoria)
                .nombre("Consulta Cobro Test")
                .duracionMinutos(30)
                .precioBase(new BigDecimal("300.00"))
                .activo(true)
                .build());

        productoTienda = inventarioProductoRepository.saveAndFlush(InventarioProducto.builder()
                .sku("SKU-COB-TIENDA-01")
                .nombre("Alimento Renal 1.5kg")
                .tipo(TipoProducto.TIENDA)
                .unidadMedida("bolsa")
                .precioUnitario(new BigDecimal("200.00"))
                .stockActual(10)
                .stockMinimo(2)
                .activo(true)
                .build());

        productoInsumo = inventarioProductoRepository.saveAndFlush(InventarioProducto.builder()
                .sku("SKU-COB-INSUMO-01")
                .nombre("Vacuna Sextuple")
                .tipo(TipoProducto.INSUMO_CLINICO)
                .unidadMedida("dosis")
                .precioUnitario(new BigDecimal("100.00"))
                .stockActual(20)
                .stockMinimo(5)
                .activo(true)
                .build());
    }

    // Verifica cobro mixto (EFECTIVO + TARJETA + TRANSFERENCIA), folios unicos, estado PAGADA y regla de inventario
    // sin doble descuento (descuenta solo PRODUCTO_TIENDA via SALIDA_VENTA y nunca INSUMO_CLINICO).
    @Test
    void cobroMixtoLiquidaOrdenDescuentaSoloProductoTiendaYNoDuplicaInsumoClinico() throws Exception {
        Cita cita = guardarCita(EstadoCita.COMPLETADA);

        // Pre-cuenta: SERVICIO (300.00) + INSUMO_CLINICO (100.00) = 400.00
        String bodyPreCuenta = """
                {
                  "idCita": %d,
                  "items": [
                    { "tipoItem": "SERVICIO", "idServicio": %d, "cantidad": 1 },
                    { "tipoItem": "INSUMO_CLINICO", "idProducto": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(cita.getIdCita(), servicioConsulta.getIdServicio(), productoInsumo.getIdProducto());

        String respPreCuenta = mockMvc.perform(post(URL_BASE + "/ordenes/pre-cuenta")
                        .with(user(CORREO_VET).roles("VETERINARIO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyPreCuenta))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Integer idOrden = JsonPath.read(respPreCuenta, "$.idOrden");

        // El cajero agrega 2 bolsas de PRODUCTO_TIENDA (2 * 200.00 = 400.00)
        // Subtotal = 800.00, IVA 16% = 128.00, Total = 928.00
        String bodyTienda = """
                {
                  "tipoItem": "PRODUCTO_TIENDA",
                  "idProducto": %d,
                  "cantidad": 2
                }
                """.formatted(productoTienda.getIdProducto());

        mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/detalles", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyTienda))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(800.00))
                .andExpect(jsonPath("$.impuestos").value(128.00))
                .andExpect(jsonPath("$.total").value(928.00));

        // Cobro mixto en una sola peticion: 300.00 EFECTIVO + 428.00 TARJETA + 200.00 TRANSFERENCIA = 928.00
        String bodyCobroMixto = """
                {
                  "pagos": [
                    { "metodoPago": "EFECTIVO", "monto": 300.00 },
                    { "metodoPago": "TARJETA", "monto": 428.00, "referenciaPago": "AUTH-551122" },
                    { "metodoPago": "TRANSFERENCIA", "monto": 200.00, "referenciaPago": "SPEI-889900" }
                  ]
                }
                """;

        String respCobro = mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/cobrar", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyCobroMixto))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PAGADA"))
                .andExpect(jsonPath("$.idCajero").value(cajeroCarlos.getIdPersonal()))
                .andExpect(jsonPath("$.totalPagado").value(928.00))
                .andExpect(jsonPath("$.saldoPendiente").value(0.00))
                .andExpect(jsonPath("$.pagos", hasSize(3)))
                .andExpect(jsonPath("$.pagos[0].folioRecibo", startsWith("REC-")))
                .andExpect(jsonPath("$.pagos[0].reciboPdfUrl").value(nullValue()))
                .andExpect(jsonPath("$.pagos[1].referenciaPago").value("AUTH-551122"))
                .andExpect(jsonPath("$.pagos[2].referenciaPago").value("SPEI-889900"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Verifica que los tres folios de recibo sean distintos entre si
        String folio1 = JsonPath.read(respCobro, "$.pagos[0].folioRecibo");
        String folio2 = JsonPath.read(respCobro, "$.pagos[1].folioRecibo");
        String folio3 = JsonPath.read(respCobro, "$.pagos[2].folioRecibo");
        assertThat(List.of(folio1, folio2, folio3)).doesNotHaveDuplicates();

        // Verifica en PostgreSQL: PRODUCTO_TIENDA paso de stock 10 -> 8 con 1 movimiento SALIDA_VENTA
        InventarioProducto tiendaActualizada = inventarioProductoRepository
                .findById(productoTienda.getIdProducto())
                .orElseThrow();
        assertThat(tiendaActualizada.getStockActual()).isEqualTo(8);

        List<MovimientoInventario> movsTienda = movimientoInventarioRepository
                .findByProductoIdProductoOrderByFechaMovimientoDescIdMovimientoDesc(productoTienda.getIdProducto());
        assertThat(movsTienda).hasSize(1);
        assertThat(movsTienda.get(0).getTipoMovimiento()).isEqualTo(TipoMovimiento.SALIDA_VENTA);
        assertThat(movsTienda.get(0).getCantidad()).isEqualTo(2);
        assertThat(movsTienda.get(0).getReferencia()).isEqualTo("Orden #" + idOrden);

        // Verifica en PostgreSQL: INSUMO_CLINICO conserva stock 20 y 0 movimientos nuevos en Kardex
        InventarioProducto insumoActualizado = inventarioProductoRepository
                .findById(productoInsumo.getIdProducto())
                .orElseThrow();
        assertThat(insumoActualizado.getStockActual()).isEqualTo(20);

        List<MovimientoInventario> movsInsumo = movimientoInventarioRepository
                .findByProductoIdProductoOrderByFechaMovimientoDescIdMovimientoDesc(productoInsumo.getIdProducto());
        assertThat(movsInsumo).isEmpty();
    }

    // Verifica pagos parciales acumulados, bloqueo de edicion/cancelacion con abonos, rechazo de sobrepago (400) y cierre.
    @Test
    void pagosParcialesBloqueanEdicionYCancelacionRechazanSobrepagoYLiquidanAlCompletar() throws Exception {
        // Venta de tienda: 1 bolsa * 200.00 -> subtotal 200.00, IVA 32.00, total 232.00
        String bodyOrden = """
                {
                  "idCliente": %d,
                  "items": [
                    { "idProducto": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(clienteAna.getIdCliente(), productoTienda.getIdProducto());

        String respOrden = mockMvc.perform(post(URL_BASE + "/ordenes")
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyOrden))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(232.00))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Integer idOrden = JsonPath.read(respOrden, "$.idOrden");
        Integer idDetalle = JsonPath.read(respOrden, "$.detalles[0].idDetalle");

        // Primer abono parcial de 100.00 -> sigue PENDIENTE_COBRO con saldo 132.00
        mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/cobrar", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "pagos": [ { "metodoPago": "EFECTIVO", "monto": 100.00 } ] }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_COBRO"))
                .andExpect(jsonPath("$.totalPagado").value(100.00))
                .andExpect(jsonPath("$.saldoPendiente").value(132.00));

        // Con un abono registrado, no se puede editar detalles ni cancelar (409) ni descontar stock aun
        assertThat(inventarioProductoRepository.findById(productoTienda.getIdProducto()).orElseThrow().getStockActual())
                .isEqualTo(10);

        mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/detalles", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "tipoItem": "PRODUCTO_TIENDA", "idProducto": %d, "cantidad": 1 }
                                """.formatted(productoTienda.getIdProducto())))
                .andExpect(status().isConflict());

        mockMvc.perform(delete(URL_BASE + "/ordenes/{idOrden}/detalles/{idDetalle}", idOrden, idDetalle)
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isConflict());

        mockMvc.perform(patch(URL_BASE + "/ordenes/{idOrden}/cancelar", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isConflict());

        // Intento de sobrepago (150.00 > saldo 132.00) -> 400 Bad Request
        mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/cobrar", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "pagos": [ { "metodoPago": "TARJETA", "monto": 150.00 } ] }
                                """))
                .andExpect(status().isBadRequest());

        // Segundo abono exacto de 132.00 -> liquida a PAGADA y descuenta stock 10 -> 9
        mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/cobrar", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "pagos": [ { "metodoPago": "TARJETA", "monto": 132.00, "referenciaPago": "AUTH-22" } ] }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PAGADA"))
                .andExpect(jsonPath("$.totalPagado").value(232.00))
                .andExpect(jsonPath("$.saldoPendiente").value(0.00))
                .andExpect(jsonPath("$.pagos", hasSize(2)));

        assertThat(inventarioProductoRepository.findById(productoTienda.getIdProducto()).orElseThrow().getStockActual())
                .isEqualTo(9);

        // Intentar cobrar nuevamente una orden ya PAGADA -> 409 Conflict
        mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/cobrar", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "pagos": [ { "metodoPago": "EFECTIVO", "monto": 10.00 } ] }
                                """))
                .andExpect(status().isConflict());
    }

    // Verifica emision de recibo (/recibo): rechazado en PENDIENTE_COBRO (409), permitido en PAGADA y aislado por cliente (403).
    @Test
    void reciboSoloDisponibleEnOrdenPagadaYRestringidoAlClienteDueno() throws Exception {
        Integer idOrden = crearOrdenTiendaDeAna();

        // Antes de pagar -> 409 Conflict
        mockMvc.perform(get(URL_BASE + "/ordenes/{idOrden}/recibo", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isConflict());

        // Liquida la orden (total 232.00)
        mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/cobrar", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "pagos": [ { "metodoPago": "EFECTIVO", "monto": 232.00 } ] }
                                """))
                .andExpect(status().isOk());

        // El cliente dueno (Ana) obtiene su recibo completo (200)
        mockMvc.perform(get(URL_BASE + "/ordenes/{idOrden}/recibo", idOrden)
                        .with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idOrden").value(idOrden))
                .andExpect(jsonPath("$.estado").value("PAGADA"))
                .andExpect(jsonPath("$.nombreCliente").value("Ana Lopez"))
                .andExpect(jsonPath("$.subtotal").value(200.00))
                .andExpect(jsonPath("$.impuestos").value(32.00))
                .andExpect(jsonPath("$.total").value(232.00))
                .andExpect(jsonPath("$.totalPagado").value(232.00))
                .andExpect(jsonPath("$.detalles", hasSize(1)))
                .andExpect(jsonPath("$.pagos", hasSize(1)))
                .andExpect(jsonPath("$.pagos[0].folioRecibo", startsWith("REC-")));

        // Otro cliente (Beto) recibe 403 Forbidden
        mockMvc.perform(get(URL_BASE + "/ordenes/{idOrden}/recibo", idOrden)
                        .with(user(CORREO_CLIENTE_BETO).roles("CLIENTE")))
                .andExpect(status().isForbidden());
    }

    // Verifica el corte/resumen diario (/resumen-diario) validando sumas exactas por metodo de pago y permisos por rol.
    @Test
    void resumenDiarioCalculaTotalesExactosPorMetodoDePagoYValidaRoles() throws Exception {
        // Toma linea base de hoy para que la prueba sea robusta aunque existan pagos previos en la BD
        String respAntes = mockMvc.perform(get(URL_BASE + "/resumen-diario")
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        BigDecimal efectivoAntes = new BigDecimal(JsonPath.read(respAntes, "$.efectivo").toString());
        BigDecimal tarjetaAntes = new BigDecimal(JsonPath.read(respAntes, "$.tarjeta").toString());
        BigDecimal transferenciaAntes = new BigDecimal(JsonPath.read(respAntes, "$.transferencia").toString());
        BigDecimal totalAntes = new BigDecimal(JsonPath.read(respAntes, "$.totalRecaudado").toString());
        int pagosAntes = ((Number) JsonPath.read(respAntes, "$.cantidadPagos")).intValue();

        Integer idOrden = crearOrdenTiendaDeAna();

        // Liquida 232.00 con pago mixto: 100.00 EFECTIVO + 82.00 TARJETA + 50.00 TRANSFERENCIA
        mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/cobrar", idOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "pagos": [
                                    { "metodoPago": "EFECTIVO", "monto": 100.00 },
                                    { "metodoPago": "TARJETA", "monto": 82.00 },
                                    { "metodoPago": "TRANSFERENCIA", "monto": 50.00 }
                                  ]
                                }
                                """))
                .andExpect(status().isOk());

        String respDespues = mockMvc.perform(get(URL_BASE + "/resumen-diario")
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(new BigDecimal(JsonPath.read(respDespues, "$.efectivo").toString()))
                .isEqualByComparingTo(efectivoAntes.add(new BigDecimal("100.00")));
        assertThat(new BigDecimal(JsonPath.read(respDespues, "$.tarjeta").toString()))
                .isEqualByComparingTo(tarjetaAntes.add(new BigDecimal("82.00")));
        assertThat(new BigDecimal(JsonPath.read(respDespues, "$.transferencia").toString()))
                .isEqualByComparingTo(transferenciaAntes.add(new BigDecimal("50.00")));
        assertThat(new BigDecimal(JsonPath.read(respDespues, "$.totalRecaudado").toString()))
                .isEqualByComparingTo(totalAntes.add(new BigDecimal("232.00")));
        assertThat(((Number) JsonPath.read(respDespues, "$.cantidadPagos")).intValue())
                .isEqualTo(pagosAntes + 3);

        // Fecha futura sin pagos devuelve ceros exactos
        mockMvc.perform(get(URL_BASE + "/resumen-diario")
                        .param("fecha", DIA_FUTURO.toString())
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.efectivo").value(0.00))
                .andExpect(jsonPath("$.tarjeta").value(0.00))
                .andExpect(jsonPath("$.transferencia").value(0.00))
                .andExpect(jsonPath("$.totalRecaudado").value(0.00))
                .andExpect(jsonPath("$.cantidadPagos").value(0))
                .andExpect(jsonPath("$.ordenesLiquidadas").value(0));

        // CLIENTE y VETERINARIO no pueden consultar el corte diario (403)
        mockMvc.perform(get(URL_BASE + "/resumen-diario")
                        .with(user(CORREO_CLIENTE_ANA).roles("CLIENTE")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(URL_BASE + "/resumen-diario")
                        .with(user(CORREO_VET).roles("VETERINARIO")))
                .andExpect(status().isForbidden());
    }

    // Verifica cancelacion exitosa sin pagos, reemision permitida para la misma cita y rechazo al cancelar orden ya cancelada/pagada.
    @Test
    void cancelarOrdenSinPagosPermiteReemisionYRechazaEstadosTerminales() throws Exception {
        Cita cita = guardarCita(EstadoCita.COMPLETADA);
        String bodyPreCuenta = """
                {
                  "idCita": %d,
                  "items": [
                    { "tipoItem": "SERVICIO", "idServicio": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(cita.getIdCita(), servicioConsulta.getIdServicio());

        String respPrimera = mockMvc.perform(post(URL_BASE + "/ordenes/pre-cuenta")
                        .with(user(CORREO_VET).roles("VETERINARIO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyPreCuenta))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Integer idPrimeraOrden = JsonPath.read(respPrimera, "$.idOrden");

        // Cancela la orden pendiente sin pagos -> 200 OK
        mockMvc.perform(patch(URL_BASE + "/ordenes/{idOrden}/cancelar", idPrimeraOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADA"))
                .andExpect(jsonPath("$.saldoPendiente").value(0.00));

        // Cancelar de nuevo una orden ya CANCELADA -> 409 Conflict
        mockMvc.perform(patch(URL_BASE + "/ordenes/{idOrden}/cancelar", idPrimeraOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isConflict());

        // Al estar cancelada la primera orden, se permite reemitir una nueva pre-cuenta para la misma cita (201)
        String respReemitida = mockMvc.perform(post(URL_BASE + "/ordenes/pre-cuenta")
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyPreCuenta))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Integer idSegundaOrden = JsonPath.read(respReemitida, "$.idOrden");
        assertThat(idSegundaOrden).isNotEqualTo(idPrimeraOrden);

        // Liquida la segunda orden (300.00 + 48.00 IVA = 348.00) y verifica que ya no puede cancelarse (409)
        mockMvc.perform(post(URL_BASE + "/ordenes/{idOrden}/cobrar", idSegundaOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "pagos": [ { "metodoPago": "EFECTIVO", "monto": 348.00 } ] }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PAGADA"));

        mockMvc.perform(patch(URL_BASE + "/ordenes/{idOrden}/cancelar", idSegundaOrden)
                        .with(user(CORREO_CAJERO).roles("CAJERO")))
                .andExpect(status().isConflict());
    }

    // METODOS AUXILIARES DE PREPARACION DE ESCENARIOS

    // Crea una orden de tienda de 1 bolsa (total 232.00) para Ana y retorna su idOrden.
    private Integer crearOrdenTiendaDeAna() throws Exception {
        String body = """
                {
                  "idCliente": %d,
                  "items": [
                    { "idProducto": %d, "cantidad": 1 }
                  ]
                }
                """.formatted(clienteAna.getIdCliente(), productoTienda.getIdProducto());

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

    // Guarda una cita clinica en el estado indicado.
    private Cita guardarCita(EstadoCita estado) {
        return citaRepository.saveAndFlush(Cita.builder()
                .mascota(mascotaFirulais)
                .servicio(servicioConsulta)
                .veterinario(vetLaura)
                .fechaHoraInicio(DIA_FUTURO.atTime(10, 0))
                .fechaHoraFin(DIA_FUTURO.atTime(10, 30))
                .costoEstimado(new BigDecimal("300.00"))
                .estado(estado)
                .build());
    }

    // Crea y persiste un usuario CLIENTE con su perfil asociado en CLIENTES.
    private Cliente guardarCliente(String correo, String nombre, String apellidos, String telefono) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo)
                .passwordHash("$2a$10$hashDePruebaParaTestsCajaCobro123456789012345678901234")
                .rol(Rol.CLIENTE)
                .activo(true)
                .build());

        return clienteRepository.saveAndFlush(Cliente.builder()
                .idUsuario(usuario.getIdUsuario())
                .nombre(nombre)
                .apellidos(apellidos)
                .telefono(telefono)
                .direccion("Av. Juarez 200")
                .build());
    }

    // Crea y persiste un usuario empleado (CAJERO o VETERINARIO) y su perfil en PERSONAL.
    private Personal guardarPersonal(String correo, Rol rol, String nombre, String apellidos, String cedula) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo)
                .passwordHash("$2a$10$hashDePruebaParaTestsCajaCobro123456789012345678901234")
                .rol(rol)
                .activo(true)
                .build());

        return personalRepository.saveAndFlush(Personal.builder()
                .usuario(usuario)
                .nombre(nombre)
                .apellidos(apellidos)
                .telefono("5555009999")
                .cedulaProfesional(cedula)
                .build());
    }
}
