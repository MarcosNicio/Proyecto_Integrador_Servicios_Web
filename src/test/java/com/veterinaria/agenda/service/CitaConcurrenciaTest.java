package com.veterinaria.agenda.service;

import com.veterinaria.agenda.dto.CitaRecepcionResponseDTO;
import com.veterinaria.agenda.dto.CitaRequestDTO;
import com.veterinaria.agenda.repository.TipoConsultorioRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.entity.SexoMascota;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.common.exception.ConflictException;
import com.veterinaria.personal.entity.HorarioPersonal;
import com.veterinaria.personal.entity.Personal;
import com.veterinaria.personal.repository.HorarioPersonalRepository;
import com.veterinaria.personal.repository.PersonalRepository;
import com.veterinaria.servicios.entity.CategoriaServicio;
import com.veterinaria.servicios.entity.Servicio;
import com.veterinaria.servicios.repository.CategoriaServicioRepository;
import com.veterinaria.servicios.repository.ServicioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Pruebas de concurrencia REAL del agendado: varios hilos piden a la vez el mismo horario.
// No usan @Transactional (cada hilo necesita su propia transacción y que los datos estén confirmados),
// así que crean datos con el sufijo "@conc.test" y los borran antes y después de cada prueba.
@SpringBootTest
class CitaConcurrenciaTest {

    private static final String SUFIJO = "@conc.test";
    private static final String HASH = "$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000";
    // Martes lejano en el que ninguna otra prueba agenda
    private static final LocalDateTime INICIO = LocalDateTime.of(2031, 7, 15, 10, 0);
    private static final int DIA_MARTES = 2;

    @Autowired private CitaService citaService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private HorarioPersonalRepository horarioPersonalRepository;
    @Autowired private TipoConsultorioRepository tipoConsultorioRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;

    private Servicio servicio;

    @BeforeEach
    void preparar() {
        limpiar();
        Integer idTipo = tipoConsultorioRepository.findByNombreIgnoreCase("Consulta").orElseThrow().getIdTipoConsultorio();
        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        servicio = servicioRepository.saveAndFlush(Servicio.builder().categoria(categoria).idTipoConsultorio(idTipo)
                .nombre("Concurrencia Test").duracionMinutos(30).precioBase(new BigDecimal("400.00")).activo(true).build());
    }

    @AfterEach
    void limpiar() {
        jdbc.update("DELETE FROM citas WHERE id_veterinario IN (SELECT p.id_personal FROM personal p "
                + "JOIN usuarios u ON u.id_usuario = p.id_usuario WHERE u.correo LIKE '%" + SUFIJO + "')");
        jdbc.update("DELETE FROM mascotas WHERE id_cliente IN (SELECT c.id_cliente FROM clientes c "
                + "JOIN usuarios u ON u.id_usuario = c.id_usuario WHERE u.correo LIKE '%" + SUFIJO + "')");
        jdbc.update("DELETE FROM clientes WHERE id_usuario IN (SELECT id_usuario FROM usuarios WHERE correo LIKE '%" + SUFIJO + "')");
        jdbc.update("DELETE FROM usuarios WHERE correo LIKE '%" + SUFIJO + "'");
        jdbc.update("DELETE FROM servicios WHERE nombre = 'Concurrencia Test'");
    }

    @Test
    void ochoPeticionesAlMismoHorarioConElMismoVeterinarioSoloUnaGana() throws Exception {
        Personal vet = veterinarioConTurno("vet" + SUFIJO);
        List<Callable<Resultado>> pedidos = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Mascota mascota = mascotaDeNuevoCliente("cliente" + i + SUFIJO);
            pedidos.add(() -> agendar(mascota, vet));
        }

        List<Resultado> resultados = ejecutarALaVez(pedidos);

        assertEquals(1, resultados.stream().filter(r -> r.cita != null).count(), "debe ganar exactamente una");
        assertEquals(7, resultados.stream().filter(r -> r.conflicto).count(), "las demás reciben 409");
        assertEquals(0, resultados.stream().filter(r -> r.otroError != null).count(), "sin otros errores");
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM citas WHERE id_veterinario = ?", Integer.class, vet.getIdPersonal()));
    }

    @Test
    void tresVeterinariosAlMismoHorarioSoloCaben_DosConsultoriosDistintos() throws Exception {
        List<Callable<Resultado>> pedidos = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Personal vet = veterinarioConTurno("vet" + i + SUFIJO);
            Mascota mascota = mascotaDeNuevoCliente("cliente" + i + SUFIJO);
            pedidos.add(() -> agendar(mascota, vet));
        }

        List<Resultado> resultados = ejecutarALaVez(pedidos);

        List<Resultado> ganadoras = resultados.stream().filter(r -> r.cita != null).toList();
        assertEquals(2, ganadoras.size(), "solo hay dos consultorios de tipo Consulta");
        assertEquals(1, resultados.stream().filter(r -> r.conflicto).count());
        assertEquals(0, resultados.stream().filter(r -> r.otroError != null).count());
        Set<Integer> consultorios = new HashSet<>();
        ganadoras.forEach(r -> consultorios.add(r.cita.getIdConsultorio()));
        assertEquals(2, consultorios.size(), "cada cita debe tener un consultorio distinto");
        assertTrue(consultorios.stream().noneMatch(java.util.Objects::isNull));
    }

    // ----- Ayudas -----

    private record Resultado(CitaRecepcionResponseDTO cita, boolean conflicto, Throwable otroError) {
    }

    private Resultado agendar(Mascota mascota, Personal vet) {
        UsuarioAdmin admin = new UsuarioAdmin();
        try {
            CitaRecepcionResponseDTO cita = citaService.agendar(
                    new CitaRequestDTO(mascota.getIdMascota(), servicio.getIdServicio(), vet.getIdPersonal(), INICIO, null),
                    admin.autenticacion());
            return new Resultado(cita, false, null);
        } catch (ConflictException e) {
            return new Resultado(null, true, null);
        } catch (Throwable e) {
            return new Resultado(null, false, e);
        }
    }

    /** Autenticación de administrador para llamar al servicio directamente, sin pasar por HTTP. */
    private static final class UsuarioAdmin {
        UsernamePasswordAuthenticationToken autenticacion() {
            return UsernamePasswordAuthenticationToken.authenticated("admin@veterinaria.com", null,
                    List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        }
    }

    /** Lanza todas las tareas a la vez (compuerta de salida común) y recoge sus resultados. */
    private List<Resultado> ejecutarALaVez(List<Callable<Resultado>> tareas) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tareas.size());
        try {
            CountDownLatch salida = new CountDownLatch(1);
            List<Future<Resultado>> futuros = new ArrayList<>();
            for (Callable<Resultado> tarea : tareas) {
                futuros.add(pool.submit(() -> {
                    salida.await();
                    return tarea.call();
                }));
            }
            salida.countDown();
            List<Resultado> resultados = new ArrayList<>();
            for (Future<Resultado> futuro : futuros) {
                resultados.add(futuro.get());
            }
            return resultados;
        } finally {
            pool.shutdownNow();
        }
    }

    private Personal veterinarioConTurno(String correo) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(Rol.VETERINARIO).build());
        Personal vet = personalRepository.saveAndFlush(Personal.builder().usuario(usuario).nombre("Prueba")
                .apellidos("Concurrencia").telefono("5552000000").cedulaProfesional("CED-" + correo.hashCode()).build());
        horarioPersonalRepository.saveAndFlush(HorarioPersonal.builder().personal(vet).diaSemana(DIA_MARTES)
                .horaInicio(LocalTime.of(9, 0)).horaFin(LocalTime.of(12, 0)).build());
        return vet;
    }

    private Mascota mascotaDeNuevoCliente(String correo) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder().correo(correo).passwordHash(HASH).rol(Rol.CLIENTE).build());
        Cliente cliente = clienteRepository.saveAndFlush(Cliente.builder().idUsuario(usuario.getIdUsuario())
                .nombre("Cliente").apellidos("Concurrencia").telefono("5551000000").build());
        return mascotaRepository.saveAndFlush(Mascota.builder().cliente(cliente).nombre("Mascota").especie("Perro")
                .sexo(SexoMascota.MACHO).activo(true).build());
    }
}
