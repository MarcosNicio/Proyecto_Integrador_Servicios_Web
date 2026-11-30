package com.veterinaria.expediente.controller;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.clientes.entity.AntecedenteClinico;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.entity.TipoAntecedente;
import com.veterinaria.clientes.repository.AntecedenteClinicoRepository;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.expediente.entity.CarnetVacunacion;
import com.veterinaria.expediente.entity.ConsultaSoap;
import com.veterinaria.expediente.entity.RecetaMedica;
import com.veterinaria.expediente.entity.TipoAplicacion;
import com.veterinaria.expediente.repository.CarnetVacunacionRepository;
import com.veterinaria.expediente.repository.ConsultaSoapRepository;
import com.veterinaria.expediente.repository.RecetaMedicaRepository;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Pruebas de integración de GET /api/expediente/mascota/{id} contra PostgreSQL real: historial completo con
// orden, recetas, carnet, curva de peso y antecedentes; mascota sin historial; y acceso por rol y propiedad.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExpedienteControllerTest {

    private static final String HASH = "$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000";
    private static final String CORREO_ANA = "ana.exp.test@correo.com";
    private static final String CORREO_BETO = "beto.exp.test@correo.com";

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private AntecedenteClinicoRepository antecedenteRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;
    @Autowired private CitaRepository citaRepository;
    @Autowired private ConsultaSoapRepository consultaRepository;
    @Autowired private RecetaMedicaRepository recetaRepository;
    @Autowired private CarnetVacunacionRepository carnetRepository;

    private Personal vet;
    private Servicio servicio;
    private Mascota firulais; // de Ana, con historial
    private Mascota michi;    // de Beto, sin historial

    @BeforeEach
    void preparar() {
        Usuario uVet = usuarioRepository.saveAndFlush(Usuario.builder().correo("vet.exp.test@veterinaria.com").passwordHash(HASH).rol(Rol.VETERINARIO).build());
        vet = personalRepository.saveAndFlush(Personal.builder().usuario(uVet).nombre("Laura").apellidos("Zamora")
                .telefono("5552000000").cedulaProfesional("CED-EXP").build());
        firulais = guardarMascota(CORREO_ANA, "Ana", "Firulais");
        michi = guardarMascota(CORREO_BETO, "Beto", "Michi");
        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        servicio = servicioRepository.saveAndFlush(Servicio.builder().categoria(categoria).nombre("Consulta Expediente Test")
                .duracionMinutos(30).precioBase(new BigDecimal("400.00")).activo(true).build());
    }

    @Test
    void elHistorialTraeConsultasRecetasCarnetCurvaDePesoYAntecedentes() throws Exception {
        ConsultaSoap vieja = consulta(firulais, LocalDateTime.of(2031, 1, 10, 9, 0), "Vacuna anual", new BigDecimal("9.50"));
        ConsultaSoap reciente = consulta(firulais, LocalDateTime.of(2031, 5, 20, 10, 0), "Vómito", new BigDecimal("10.20"));
        consulta(firulais, LocalDateTime.of(2031, 3, 1, 11, 0), "Control sin peso", null);
        receta(reciente, "Metronidazol 250 mg");
        receta(reciente, "Probiótico");
        carnet(firulais, vieja, "Rabia", LocalDate.of(2031, 1, 10));
        carnet(firulais, null, "Desparasitante interno", LocalDate.of(2031, 4, 1)); // suelta, sin consulta
        antecedenteRepository.saveAndFlush(AntecedenteClinico.builder().mascota(firulais).tipo(TipoAntecedente.ALERGIA)
                .descripcion("Penicilina").fechaRegistro(LocalDate.of(2030, 12, 1)).build());

        ver(CORREO_ANA, "CLIENTE", firulais)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mascota.nombre").value("Firulais"))
                .andExpect(jsonPath("$.mascota.pesoActualKg").value(10.00))
                .andExpect(jsonPath("$.antecedentes", hasSize(1)))
                .andExpect(jsonPath("$.antecedentes[0].descripcion").value("Penicilina"))
                // consultas de la más reciente a la más antigua
                .andExpect(jsonPath("$.consultas[*].motivoConsulta").value(contains("Vómito", "Control sin peso", "Vacuna anual")))
                .andExpect(jsonPath("$.consultas[0].nombreVeterinario").value("Laura Zamora"))
                .andExpect(jsonPath("$.consultas[0].recetas[*].medicamentosDosis").value(contains("Metronidazol 250 mg", "Probiótico")))
                .andExpect(jsonPath("$.consultas[2].recetas", empty()))
                .andExpect(jsonPath("$.consultas[2].aplicaciones[0].nombreBiologico").value("Rabia"))
                .andExpect(jsonPath("$.consultas[0].aplicaciones", empty()))
                // el carnet completo incluye la aplicación suelta, de la más reciente a la más antigua
                .andExpect(jsonPath("$.carnet[*].nombreBiologico").value(contains("Desparasitante interno", "Rabia")))
                .andExpect(jsonPath("$.carnet[0].idConsulta").value(nullValue()))
                // curva de peso de la más antigua a la más reciente, sin la consulta que no midió peso
                .andExpect(jsonPath("$.curvaPeso[*].pesoKg").value(contains(9.50, 10.20)));
    }

    @Test
    void unaMascotaSinHistorialDevuelveListasVacias() throws Exception {
        ver("admin@veterinaria.com", "ADMIN", michi)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mascota.nombre").value("Michi"))
                .andExpect(jsonPath("$.antecedentes", empty()))
                .andExpect(jsonPath("$.consultas", empty()))
                .andExpect(jsonPath("$.carnet", empty()))
                .andExpect(jsonPath("$.curvaPeso", empty()));
    }

    @Test
    void permisosPorRolYPropiedadDeLaMascota() throws Exception {
        ver(CORREO_ANA, "CLIENTE", michi).andExpect(status().isForbidden());          // mascota de otro cliente
        ver(CORREO_BETO, "CLIENTE", michi).andExpect(status().isOk());
        ver("vet.exp.test@veterinaria.com", "VETERINARIO", firulais).andExpect(status().isOk()); // cualquier mascota
        ver("caja@veterinaria.com", "CAJERO", firulais).andExpect(status().isForbidden());       // información clínica
        mockMvc.perform(get("/api/expediente/mascota/" + firulais.getIdMascota()).with(anonymous()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unaMascotaInexistenteDa404() throws Exception {
        mockMvc.perform(get("/api/expediente/mascota/999999").with(user("admin@veterinaria.com").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    // ----- Ayudas -----

    private ResultActions ver(String correo, String rol, Mascota m) throws Exception {
        return mockMvc.perform(get("/api/expediente/mascota/" + m.getIdMascota()).with(user(correo).roles(rol)));
    }

    private Mascota guardarMascota(String correo, String nombreCliente, String nombreMascota) {
        Usuario u = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(Rol.CLIENTE).build());
        Cliente c = clienteRepository.saveAndFlush(Cliente.builder().idUsuario(u.getIdUsuario()).nombre(nombreCliente)
                .apellidos("Prueba").telefono("5551000" + Math.abs(correo.hashCode() % 1000)).build());
        return mascotaRepository.saveAndFlush(Mascota.builder().cliente(c).nombre(nombreMascota).especie("Perro")
                .sexo(SexoMascota.MACHO).pesoActualKg(new BigDecimal("10.00")).activo(true).build());
    }

    private ConsultaSoap consulta(Mascota m, LocalDateTime fecha, String motivo, BigDecimal peso) {
        Cita cita = citaRepository.saveAndFlush(Cita.builder().mascota(m).servicio(servicio).veterinario(vet)
                .fechaHoraInicio(fecha).fechaHoraFin(fecha.plusMinutes(30)).costoEstimado(new BigDecimal("400.00"))
                .estado(EstadoCita.COMPLETADA).build());
        return consultaRepository.saveAndFlush(ConsultaSoap.builder().cita(cita).mascota(m).veterinario(vet)
                .fechaConsulta(fecha).motivoConsulta(motivo).pesoKg(peso).diagnostico("Dx " + motivo).build());
    }

    private void receta(ConsultaSoap c, String texto) {
        recetaRepository.saveAndFlush(RecetaMedica.builder().consulta(c).medicamentosDosis(texto).build());
    }

    private void carnet(Mascota m, ConsultaSoap c, String biologico, LocalDate fecha) {
        carnetRepository.saveAndFlush(CarnetVacunacion.builder().mascota(m).consulta(c)
                .tipo(c == null ? TipoAplicacion.DESPARASITACION : TipoAplicacion.VACUNA)
                .nombreBiologico(biologico).fechaAplicacion(fecha).build());
    }
}
