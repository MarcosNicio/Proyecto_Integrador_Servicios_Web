package com.veterinaria.documentos.controller;

import com.jayway.jsonpath.JsonPath;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.caja.repository.PagoRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.expediente.entity.ConsultaSoap;
import com.veterinaria.expediente.entity.RecetaMedica;
import com.veterinaria.expediente.repository.ConsultaSoapRepository;
import com.veterinaria.expediente.repository.RecetaMedicaRepository;
import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.inventario.entity.TipoProducto;
import com.veterinaria.inventario.repository.InventarioProductoRepository;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integración de GET /api/recetas/{id}/pdf y GET /api/pagos/{id}/pdf contra PostgreSQL real:
// el PDF descargado trae los datos de la receta y del recibo, se guarda su dirección y se respetan los permisos.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DocumentoPdfControllerTest {

    private static final String HASH = "$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000";
    private static final String CORREO_VET = "vet.pdf.test@veterinaria.com";
    private static final String CORREO_CAJA = "caja.pdf.test@veterinaria.com";
    private static final String CORREO_ANA = "ana.pdf.test@correo.com";
    private static final String CORREO_BETO = "beto.pdf.test@correo.com";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;
    @Autowired private CitaRepository citaRepository;
    @Autowired private ConsultaSoapRepository consultaRepository;
    @Autowired private RecetaMedicaRepository recetaRepository;
    @Autowired private InventarioProductoRepository productoRepository;
    @Autowired private PagoRepository pagoRepository;

    private Cliente clienteAna;
    private Mascota firulais;
    private RecetaMedica receta;

    @BeforeEach
    void preparar() {
        Personal vet = guardarPersonal(CORREO_VET, Rol.VETERINARIO, "CED-PDF-77");
        guardarPersonal(CORREO_CAJA, Rol.CAJERO, null);
        clienteAna = guardarCliente(CORREO_ANA, "Ana");
        guardarCliente(CORREO_BETO, "Beto");
        firulais = mascotaRepository.saveAndFlush(Mascota.builder().cliente(clienteAna).nombre("Firulais").especie("Perro")
                .raza("Labrador").sexo(SexoMascota.MACHO).pesoActualKg(new BigDecimal("12.40")).activo(true).build());

        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        Servicio servicio = servicioRepository.saveAndFlush(Servicio.builder().categoria(categoria).nombre("Consulta PDF Test")
                .duracionMinutos(30).precioBase(new BigDecimal("400.00")).activo(true).build());
        LocalDateTime fecha = LocalDateTime.of(2031, 6, 9, 10, 0);
        Cita cita = citaRepository.saveAndFlush(Cita.builder().mascota(firulais).servicio(servicio).veterinario(vet)
                .fechaHoraInicio(fecha).fechaHoraFin(fecha.plusMinutes(30)).costoEstimado(new BigDecimal("400.00"))
                .estado(EstadoCita.COMPLETADA).build());
        ConsultaSoap consulta = consultaRepository.saveAndFlush(ConsultaSoap.builder().cita(cita).mascota(firulais).veterinario(vet)
                .fechaConsulta(fecha).motivoConsulta("Vómito desde ayer").diagnostico("Gastroenteritis leve")
                .observacionesPlan("Dieta blanda").build());
        receta = recetaRepository.saveAndFlush(RecetaMedica.builder().consulta(consulta)
                .medicamentosDosis("Metronidazol 250 mg cada 12 h").indicaciones("Darlo con comida").build());
    }

    @Test
    void laRecetaSeDescargaEnPdfConLosDatosDeLaConsulta() throws Exception {
        MvcResult resultado = pdfReceta(CORREO_ANA, "CLIENTE", receta.getIdReceta())
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", startsWith("inline")))
                .andExpect(header().string("Content-Disposition", containsString("receta-REC-" + String.format("%06d", receta.getIdReceta()))))
                .andReturn();

        String texto = texto(resultado.getResponse().getContentAsByteArray());
        for (String esperado : new String[]{"Clínica Veterinaria", "Dirección por configurar", "Teléfono por configurar", "RECETA MÉDICA", "Firulais", "Labrador", "Ana Prueba", "Prueba Pdf", "CED-PDF-77",
                "Vómito desde ayer", "Gastroenteritis leve", "Metronidazol 250 mg cada 12 h", "Darlo con comida", "Dieta blanda"}) {
            assertTrue(texto.contains(esperado), "falta en la receta: " + esperado + "\n" + texto);
        }
        // la primera descarga guarda la dirección del documento
        assertEquals("/api/recetas/" + receta.getIdReceta() + "/pdf",
                recetaRepository.findById(receta.getIdReceta()).orElseThrow().getArchivoPdfUrl());
    }

    @Test
    void laRecetaLaVenElVeterinarioYElAdminPeroNoElCajeroNiOtroCliente() throws Exception {
        pdfReceta(CORREO_VET, "VETERINARIO", receta.getIdReceta()).andExpect(status().isOk());
        pdfReceta("admin@veterinaria.com", "ADMIN", receta.getIdReceta()).andExpect(status().isOk());
        pdfReceta(CORREO_BETO, "CLIENTE", receta.getIdReceta()).andExpect(status().isForbidden());
        pdfReceta(CORREO_CAJA, "CAJERO", receta.getIdReceta()).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recetas/" + receta.getIdReceta() + "/pdf").with(anonymous())).andExpect(status().isUnauthorized());
        pdfReceta("admin@veterinaria.com", "ADMIN", 999999).andExpect(status().isNotFound());
    }

    @Test
    void elReciboDeUnaOrdenPagadaSeDescargaEnPdfConFolioDesgloseYTotales() throws Exception {
        int idOrden = crearOrdenTienda();
        cobrar(idOrden, "116.00").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("PAGADA"));
        int idPago = pagoRepository.findByOrdenIdOrdenOrderByFechaPagoAscIdPagoAsc(idOrden).get(0).getIdPago();
        String folio = pagoRepository.findById(idPago).orElseThrow().getFolioRecibo();

        MvcResult resultado = pdfPago(CORREO_ANA, "CLIENTE", idPago)
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", containsString("recibo-" + folio)))
                .andReturn();

        String texto = texto(resultado.getResponse().getContentAsByteArray());
        for (String esperado : new String[]{"Clínica Veterinaria", "RECIBO DE PAGO", folio, "Ana Prueba", "Shampoo PDF", "$100.00", "$16.00", "$116.00", "EFECTIVO"}) {
            assertTrue(texto.contains(esperado), "falta en el recibo: " + esperado + "\n" + texto);
        }
        assertEquals("/api/pagos/" + idPago + "/pdf", pagoRepository.findById(idPago).orElseThrow().getReciboPdfUrl());

        pdfPago(CORREO_CAJA, "CAJERO", idPago).andExpect(status().isOk());
        pdfPago("admin@veterinaria.com", "ADMIN", idPago).andExpect(status().isOk());
    }

    @Test
    void elReciboDeUnPagoNoEsDeOtroClienteNiDelVeterinarioNiDeUnaOrdenSinLiquidar() throws Exception {
        int idOrden = crearOrdenTienda();
        // abono parcial: la orden sigue pendiente y todavía no hay recibo
        cobrar(idOrden, "50.00").andExpect(status().isOk());
        int idPago = pagoRepository.findByOrdenIdOrdenOrderByFechaPagoAscIdPagoAsc(idOrden).get(0).getIdPago();
        pdfPago(CORREO_CAJA, "CAJERO", idPago).andExpect(status().isConflict());

        cobrar(idOrden, "66.00").andExpect(status().isOk());
        pdfPago(CORREO_BETO, "CLIENTE", idPago).andExpect(status().isForbidden());
        pdfPago(CORREO_VET, "VETERINARIO", idPago).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/pagos/" + idPago + "/pdf").with(anonymous())).andExpect(status().isUnauthorized());
        pdfPago("admin@veterinaria.com", "ADMIN", 999999).andExpect(status().isNotFound());
        // con la orden liquidada, cada uno de los dos pagos tiene su propio recibo
        int idSegundo = pagoRepository.findByOrdenIdOrdenOrderByFechaPagoAscIdPagoAsc(idOrden).get(1).getIdPago();
        pdfPago(CORREO_ANA, "CLIENTE", idPago).andExpect(status().isOk());
        pdfPago(CORREO_ANA, "CLIENTE", idSegundo).andExpect(status().isOk());
    }

    // ----- Ayudas -----

    private ResultActions pdfReceta(String correo, String rol, int id) throws Exception {
        return mockMvc.perform(get("/api/recetas/" + id + "/pdf").with(user(correo).roles(rol)));
    }

    private ResultActions pdfPago(String correo, String rol, int id) throws Exception {
        return mockMvc.perform(get("/api/pagos/" + id + "/pdf").with(user(correo).roles(rol)));
    }

    private int crearOrdenTienda() throws Exception {
        InventarioProducto producto = productoRepository.saveAndFlush(InventarioProducto.builder().sku("PDF-TIE")
                .nombre("Shampoo PDF").tipo(TipoProducto.TIENDA).unidadMedida("pieza")
                .precioUnitario(new BigDecimal("100.00")).stockActual(5).stockMinimo(1).activo(true).build());
        String orden = mockMvc.perform(post("/api/caja/ordenes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idCliente\":" + clienteAna.getIdCliente() + ",\"items\":[{\"idProducto\":"
                                + producto.getIdProducto() + ",\"cantidad\":1}]}")
                        .with(user(CORREO_CAJA).roles("CAJERO")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(orden, "$.idOrden");
    }

    private ResultActions cobrar(int idOrden, String monto) throws Exception {
        return mockMvc.perform(post("/api/caja/ordenes/" + idOrden + "/cobrar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"pagos\":[{\"metodoPago\":\"EFECTIVO\",\"monto\":" + monto + "}]}")
                .with(user(CORREO_CAJA).roles("CAJERO")));
    }

    private String texto(byte[] pdf) throws IOException {
        assertNotNull(pdf);
        assertTrue(pdf.length > 500, "el PDF está vacío");
        assertEquals("%PDF", new String(pdf, 0, 4, java.nio.charset.StandardCharsets.US_ASCII));
        PdfReader lector = new PdfReader(pdf);
        try {
            PdfTextExtractor extractor = new PdfTextExtractor(lector);
            StringBuilder texto = new StringBuilder();
            for (int p = 1; p <= lector.getNumberOfPages(); p++) {
                texto.append(extractor.getTextFromPage(p)).append('\n');
            }
            return texto.toString();
        } finally {
            lector.close();
        }
    }

    private Personal guardarPersonal(String correo, Rol rol, String cedula) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(rol).build());
        return personalRepository.saveAndFlush(Personal.builder().usuario(usuario).nombre("Prueba").apellidos("Pdf")
                .telefono("5552000000").cedulaProfesional(cedula).build());
    }

    private Cliente guardarCliente(String correo, String nombre) {
        Usuario u = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(Rol.CLIENTE).build());
        return clienteRepository.saveAndFlush(Cliente.builder().idUsuario(u.getIdUsuario()).nombre(nombre).apellidos("Prueba")
                .telefono("5551000" + Math.abs(correo.hashCode() % 1000)).build());
    }
}
