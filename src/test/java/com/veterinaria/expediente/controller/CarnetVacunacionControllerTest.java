package com.veterinaria.expediente.controller;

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
import com.veterinaria.expediente.entity.ConsultaSoap;
import com.veterinaria.expediente.repository.ConsultaSoapRepository;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integración de POST /api/carnet-vacunacion y GET /api/carnet-vacunacion/mascota/{id}
// contra PostgreSQL real: registro suelto o ligado a una consulta, validaciones y acceso por rol y propiedad.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CarnetVacunacionControllerTest {

    private static final String URL = "/api/carnet-vacunacion";
    private static final String HASH = "$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000";
    private static final String CORREO_VET = "vet.carnet.test@veterinaria.com";
    private static final String CORREO_ANA = "ana.carnet.test@correo.com";
    private static final String CORREO_BETO = "beto.carnet.test@correo.com";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;
    @Autowired private CitaRepository citaRepository;
    @Autowired private ConsultaSoapRepository consultaRepository;
    @Autowired private InventarioProductoRepository productoRepository;

    private Mascota firulais; // de Ana
    private Mascota michi;    // de Beto
    private ConsultaSoap consultaDeFirulais;
    private InventarioProducto vacuna;

    @BeforeEach
    void preparar() {
        Usuario uVet = usuarioRepository.saveAndFlush(Usuario.builder().correo(CORREO_VET).passwordHash(HASH).rol(Rol.VETERINARIO).build());
        Personal vet = personalRepository.saveAndFlush(Personal.builder().usuario(uVet).nombre("Laura").apellidos("Zamora")
                .telefono("5552000000").cedulaProfesional("CED-CAR").build());
        firulais = guardarMascota(CORREO_ANA, "Firulais");
        michi = guardarMascota(CORREO_BETO, "Michi");
        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        Servicio servicio = servicioRepository.saveAndFlush(Servicio.builder().categoria(categoria).nombre("Consulta Carnet Test")
                .duracionMinutos(30).precioBase(new BigDecimal("400.00")).activo(true).build());
        LocalDateTime fecha = LocalDateTime.of(2031, 2, 1, 9, 0);
        Cita cita = citaRepository.saveAndFlush(Cita.builder().mascota(firulais).servicio(servicio).veterinario(vet)
                .fechaHoraInicio(fecha).fechaHoraFin(fecha.plusMinutes(30)).costoEstimado(new BigDecimal("400.00"))
                .estado(EstadoCita.COMPLETADA).build());
        consultaDeFirulais = consultaRepository.saveAndFlush(ConsultaSoap.builder().cita(cita).mascota(firulais)
                .veterinario(vet).fechaConsulta(fecha).motivoConsulta("Revisión").diagnostico("Sano").build());
        vacuna = productoRepository.saveAndFlush(InventarioProducto.builder().sku("CAR-VAC").nombre("Vacuna Rabia")
                .tipo(TipoProducto.MEDICAMENTO).unidadMedida("dosis").precioUnitario(new BigDecimal("150.00"))
                .stockActual(5).stockMinimo(1).activo(true).build());
    }

    @Test
    void elVeterinarioRegistraUnaVacunaSueltaYApareceEnElCarnet() throws Exception {
        registrar(CORREO_VET, "VETERINARIO", "{\"idMascota\":%d,\"tipo\":\"VACUNA\",\"nombreBiologico\":\"Rabia\",\"lote\":\"L-1\",\"fechaProximaDosis\":\"%s\",\"idProducto\":%d}"
                .formatted(firulais.getIdMascota(), LocalDate.now().plusYears(1), vacuna.getIdProducto()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombreBiologico").value("Rabia"))
                .andExpect(jsonPath("$.fechaAplicacion").value(LocalDate.now().toString()))
                .andExpect(jsonPath("$.idConsulta").value(nullValue()))
                .andExpect(jsonPath("$.idProducto").value(vacuna.getIdProducto()));
        // no descuenta inventario
        assertEquals(5, productoRepository.findById(vacuna.getIdProducto()).orElseThrow().getStockActual());

        registrar("admin@veterinaria.com", "ADMIN", "{\"idMascota\":%d,\"tipo\":\"DESPARASITACION\",\"nombreBiologico\":\"Interno\",\"fechaAplicacion\":\"%s\"}"
                .formatted(firulais.getIdMascota(), LocalDate.now().minusDays(30)))
                .andExpect(status().isCreated());

        ver(CORREO_ANA, "CLIENTE", firulais)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nombreBiologico").value(contains("Rabia", "Interno"))); // más reciente primero
    }

    @Test
    void sePuedeLigarAUnaConsultaDeLaMismaMascotaPeroNoDeOtra() throws Exception {
        registrar(CORREO_VET, "VETERINARIO", "{\"idMascota\":%d,\"tipo\":\"VACUNA\",\"nombreBiologico\":\"Moquillo\",\"idConsulta\":%d}"
                .formatted(firulais.getIdMascota(), consultaDeFirulais.getIdConsulta()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idConsulta").value(consultaDeFirulais.getIdConsulta()));
        registrar(CORREO_VET, "VETERINARIO", "{\"idMascota\":%d,\"tipo\":\"VACUNA\",\"nombreBiologico\":\"Moquillo\",\"idConsulta\":%d}"
                .formatted(michi.getIdMascota(), consultaDeFirulais.getIdConsulta()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("no pertenece")));
    }

    @Test
    void validacionesDeFechasYDeCampos() throws Exception {
        String base = "{\"idMascota\":" + firulais.getIdMascota() + ",\"tipo\":\"VACUNA\",\"nombreBiologico\":\"Rabia\"";
        registrar(CORREO_VET, "VETERINARIO", base + ",\"fechaAplicacion\":\"" + LocalDate.now().plusDays(1) + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("futura")));
        registrar(CORREO_VET, "VETERINARIO", base + ",\"fechaProximaDosis\":\"" + LocalDate.now() + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(containsString("posterior")));
        registrar(CORREO_VET, "VETERINARIO", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.idMascota").exists()).andExpect(jsonPath("$.errors.tipo").exists())
                .andExpect(jsonPath("$.errors.nombreBiologico").exists());
        registrar(CORREO_VET, "VETERINARIO", "{\"idMascota\":999999,\"tipo\":\"VACUNA\",\"nombreBiologico\":\"Rabia\"}")
                .andExpect(status().isNotFound());
        registrar(CORREO_VET, "VETERINARIO", base + ",\"idProducto\":999999}").andExpect(status().isNotFound());
        registrar(CORREO_VET, "VETERINARIO", base + ",\"idConsulta\":999999}").andExpect(status().isNotFound());

        firulais.setActivo(false);
        mascotaRepository.saveAndFlush(firulais);
        registrar(CORREO_VET, "VETERINARIO", base + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("dada de baja")));
    }

    @Test
    void permisosPorRolYPropiedadDeLaMascota() throws Exception {
        String cuerpo = "{\"idMascota\":" + firulais.getIdMascota() + ",\"tipo\":\"VACUNA\",\"nombreBiologico\":\"Rabia\"}";
        registrar(CORREO_ANA, "CLIENTE", cuerpo).andExpect(status().isForbidden());
        registrar("caja@veterinaria.com", "CAJERO", cuerpo).andExpect(status().isForbidden());
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpo).with(anonymous()))
                .andExpect(status().isUnauthorized());

        ver(CORREO_ANA, "CLIENTE", michi).andExpect(status().isForbidden());      // carnet ajeno
        ver(CORREO_BETO, "CLIENTE", michi).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        ver(CORREO_VET, "VETERINARIO", firulais).andExpect(status().isOk());
        ver("caja@veterinaria.com", "CAJERO", firulais).andExpect(status().isForbidden());
        mockMvc.perform(get(URL + "/mascota/999999").with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    // ----- Ayudas -----

    private ResultActions registrar(String correo, String rol, String cuerpo) throws Exception {
        return mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(cuerpo).with(user(correo).roles(rol)));
    }

    private ResultActions ver(String correo, String rol, Mascota m) throws Exception {
        return mockMvc.perform(get(URL + "/mascota/" + m.getIdMascota()).with(user(correo).roles(rol)));
    }

    private Mascota guardarMascota(String correo, String nombre) {
        Usuario u = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(Rol.CLIENTE).build());
        Cliente c = clienteRepository.saveAndFlush(Cliente.builder().idUsuario(u.getIdUsuario()).nombre("Cliente")
                .apellidos("Prueba").telefono("5551000" + Math.abs(correo.hashCode() % 1000)).build());
        return mascotaRepository.saveAndFlush(Mascota.builder().cliente(c).nombre(nombre).especie("Perro")
                .sexo(SexoMascota.MACHO).activo(true).build());
    }
}
