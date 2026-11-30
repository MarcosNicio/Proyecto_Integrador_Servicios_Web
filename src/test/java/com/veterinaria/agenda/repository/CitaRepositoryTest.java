package com.veterinaria.agenda.repository;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.Consultorio;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.entity.TipoConsultorio;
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
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Pruebas de la entidad Cita, el enum EstadoCita y CitaRepository contra PostgreSQL real.
// Que la clase arranque confirma que Cita coincide con la tabla CITAS (incluyendo hora_llegada,
// motivo_cancelacion y el CHECK actualizado con NO_SHOW bajo ddl-auto=validate).
// Cada prueba corre en transacción con rollback automático al terminar.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CitaRepositoryTest {

    // Día futuro fijo para aislar las pruebas de citas reales existentes en la base
    private static final LocalDate DIA_PRUEBA = LocalDate.of(2031, 5, 15);
    private static final Set<EstadoCita> ESTADOS_LIBERAN_HORARIO =
            EnumSet.of(EstadoCita.CANCELADA, EstadoCita.NO_SHOW);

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

    @Autowired
    private EntityManager entityManager;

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
    void prepararDatosBase() {
        clienteAna = guardarCliente("ana.cita.repo@correo.com", "Ana", "López", "5551110001");
        clienteBeto = guardarCliente("beto.cita.repo@correo.com", "Beto", "Pérez", "5551110002");

        mascotaFirulais = guardarMascota(clienteAna, "Firulais", "Perro", SexoMascota.MACHO);
        mascotaMichi = guardarMascota(clienteBeto, "Michi", "Gato", SexoMascota.HEMBRA);

        vetLaura = guardarVeterinario("laura.cita.repo@veterinaria.com", "Laura", "Zamora", "CED-REPO-01");
        vetCarlos = guardarVeterinario("carlos.cita.repo@veterinaria.com", "Carlos", "Méndez", "CED-REPO-02");

        TipoConsultorio tipoConsulta = tipoConsultorioRepository.findByNombreIgnoreCase("Consulta").orElseThrow();
        consultorio1 = consultorioRepository.findByNombreIgnoreCase("Consultorio 1").orElseThrow();
        consultorio2 = consultorioRepository.findByNombreIgnoreCase("Consultorio 2").orElseThrow();

        CategoriaServicio categoria = categoriaServicioRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        servicioConsulta = servicioRepository.saveAndFlush(Servicio.builder()
                .categoria(categoria)
                .idTipoConsultorio(tipoConsulta.getIdTipoConsultorio())
                .nombre("Consulta Repo Test")
                .duracionMinutos(30)
                .precioBase(new BigDecimal("350.00"))
                .activo(true)
                .build());
    }

    @Test
    void guardarCitaAsignaDefaultsDePrePersistYCargaDetalleConEntityGraph() {
        Cita guardada = citaRepository.saveAndFlush(Cita.builder()
                .mascota(mascotaFirulais)
                .servicio(servicioConsulta)
                .veterinario(vetLaura)
                .consultorio(consultorio1)
                .fechaHoraInicio(DIA_PRUEBA.atTime(9, 0))
                .fechaHoraFin(DIA_PRUEBA.atTime(9, 30))
                .costoEstimado(new BigDecimal("350.00"))
                .estado(null)
                .build());

        assertThat(guardada.getIdCita()).isNotNull();
        assertThat(guardada.getEstado()).isEqualTo(EstadoCita.PENDIENTE);
        assertThat(guardada.getCreatedAt()).isNotNull();
        assertThat(guardada.getHoraLlegada()).isNull();
        assertThat(guardada.getMotivoCancelacion()).isNull();

        entityManager.clear();

        Cita detalle = citaRepository.findByIdCita(guardada.getIdCita()).orElseThrow();
        assertThat(detalle.getMascota().getNombre()).isEqualTo("Firulais");
        assertThat(detalle.getMascota().getCliente().getNombre()).isEqualTo("Ana");
        assertThat(detalle.getServicio().getNombre()).isEqualTo("Consulta Repo Test");
        assertThat(detalle.getVeterinario().getNombre()).isEqualTo("Laura");
        assertThat(detalle.getConsultorio().getNombre()).isEqualTo("Consultorio 1");
        assertThat(detalle.getConsultorio().getTipoConsultorio().getNombre()).isEqualTo("Consulta");
    }

    @Test
    void laBaseRechazaFechaFinAnteriorOIgualAlInicio() {
        Cita finAntes = Cita.builder()
                .mascota(mascotaFirulais)
                .servicio(servicioConsulta)
                .veterinario(vetLaura)
                .fechaHoraInicio(DIA_PRUEBA.atTime(10, 0))
                .fechaHoraFin(DIA_PRUEBA.atTime(9, 30))
                .costoEstimado(new BigDecimal("350.00"))
                .build();

        assertThatThrownBy(() -> citaRepository.saveAndFlush(finAntes))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void laBaseRechazaCostoEstimadoNegativo() {
        Cita costoNegativo = Cita.builder()
                .mascota(mascotaFirulais)
                .servicio(servicioConsulta)
                .veterinario(vetLaura)
                .fechaHoraInicio(DIA_PRUEBA.atTime(10, 0))
                .fechaHoraFin(DIA_PRUEBA.atTime(10, 30))
                .costoEstimado(new BigDecimal("-50.00"))
                .build();

        assertThatThrownBy(() -> citaRepository.saveAndFlush(costoNegativo))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void soportaHoraLlegadaMotivoCancelacionYEstadoNoShow() {
        LocalDateTime llegada = DIA_PRUEBA.atTime(9, 5);
        Cita enSala = guardarCita(mascotaFirulais, vetLaura, consultorio1,
                DIA_PRUEBA.atTime(9, 0), DIA_PRUEBA.atTime(9, 30), EstadoCita.EN_SALA_ESPERA, llegada, null);

        Cita cancelada = guardarCita(mascotaMichi, vetCarlos, consultorio2,
                DIA_PRUEBA.atTime(10, 0), DIA_PRUEBA.atTime(10, 30), EstadoCita.CANCELADA, null, "Cliente reprogramó");

        Cita noShow = guardarCita(mascotaFirulais, vetLaura, consultorio1,
                DIA_PRUEBA.atTime(11, 0), DIA_PRUEBA.atTime(11, 30), EstadoCita.NO_SHOW, null, null);

        entityManager.clear();

        assertThat(citaRepository.findByIdCita(enSala.getIdCita()).orElseThrow().getHoraLlegada()).isEqualTo(llegada);
        assertThat(citaRepository.findByIdCita(cancelada.getIdCita()).orElseThrow().getMotivoCancelacion())
                .isEqualTo("Cliente reprogramó");
        assertThat(citaRepository.findByIdCita(noShow.getIdCita()).orElseThrow().getEstado())
                .isEqualTo(EstadoCita.NO_SHOW);
    }

    @Test
    void consultaPorRangoDeFechasOrdenaCronologicamenteYUsaLimiteSuperiorExclusivo() {
        Cita cita11 = guardarCita(mascotaFirulais, vetLaura, consultorio1,
                DIA_PRUEBA.atTime(11, 0), DIA_PRUEBA.atTime(11, 30), EstadoCita.PENDIENTE, null, null);
        Cita cita09 = guardarCita(mascotaMichi, vetCarlos, consultorio2,
                DIA_PRUEBA.atTime(9, 0), DIA_PRUEBA.atTime(9, 30), EstadoCita.PENDIENTE, null, null);
        Cita cita2330 = guardarCita(mascotaFirulais, vetLaura, null,
                DIA_PRUEBA.atTime(23, 30), DIA_PRUEBA.plusDays(1).atTime(0, 0), EstadoCita.PENDIENTE, null, null);
        // Cita justo a las 00:00 del día siguiente: debe quedar fuera del rango [dia 00:00, dia+1 00:00)
        guardarCita(mascotaMichi, vetCarlos, null,
                DIA_PRUEBA.plusDays(1).atTime(0, 0), DIA_PRUEBA.plusDays(1).atTime(0, 30), EstadoCita.PENDIENTE, null, null);

        List<Cita> resultado = citaRepository
                .findByFechaHoraInicioGreaterThanEqualAndFechaHoraInicioLessThanOrderByFechaHoraInicioAscIdCitaAsc(
                        DIA_PRUEBA.atStartOfDay(), DIA_PRUEBA.plusDays(1).atStartOfDay()
                );

        assertThat(resultado)
                .extracting(Cita::getIdCita)
                .containsExactly(cita09.getIdCita(), cita11.getIdCita(), cita2330.getIdCita());
    }

    @Test
    void consultaSalaDeEsperaOrdenaPorHoraDeLlegadaAscendente() {
        // Michi tiene cita programada más tarde, pero llegó primero a recepción
        Cita llegoSegundo = guardarCita(mascotaFirulais, vetLaura, consultorio1,
                DIA_PRUEBA.atTime(9, 0), DIA_PRUEBA.atTime(9, 30),
                EstadoCita.EN_SALA_ESPERA, DIA_PRUEBA.atTime(8, 55), null);
        Cita llegoPrimero = guardarCita(mascotaMichi, vetCarlos, consultorio2,
                DIA_PRUEBA.atTime(10, 0), DIA_PRUEBA.atTime(10, 30),
                EstadoCita.EN_SALA_ESPERA, DIA_PRUEBA.atTime(8, 40), null);
        // Cita pendiente: no debe aparecer en sala de espera
        Cita pendiente = guardarCita(mascotaFirulais, vetLaura, null,
                DIA_PRUEBA.atTime(11, 0), DIA_PRUEBA.atTime(11, 30),
                EstadoCita.PENDIENTE, null, null);

        List<Cita> sala = citaRepository.findByEstadoOrderByHoraLlegadaAscIdCitaAsc(EstadoCita.EN_SALA_ESPERA);

        List<Integer> ids = sala.stream().map(Cita::getIdCita).toList();
        assertThat(ids).contains(llegoPrimero.getIdCita(), llegoSegundo.getIdCita());
        assertThat(ids).doesNotContain(pendiente.getIdCita());
        assertThat(ids.indexOf(llegoPrimero.getIdCita())).isLessThan(ids.indexOf(llegoSegundo.getIdCita()));
    }

    @Test
    void filtraPorClienteVeterinarioYMascotaEnOrdenCronologico() {
        Cita citaAnaTarde = guardarCita(mascotaFirulais, vetLaura, consultorio1,
                DIA_PRUEBA.atTime(15, 0), DIA_PRUEBA.atTime(15, 30), EstadoCita.PENDIENTE, null, null);
        Cita citaAnaTemprano = guardarCita(mascotaFirulais, vetCarlos, consultorio2,
                DIA_PRUEBA.atTime(9, 0), DIA_PRUEBA.atTime(9, 30), EstadoCita.PENDIENTE, null, null);
        Cita citaBeto = guardarCita(mascotaMichi, vetLaura, consultorio1,
                DIA_PRUEBA.atTime(10, 0), DIA_PRUEBA.atTime(10, 30), EstadoCita.PENDIENTE, null, null);

        assertThat(citaRepository.findByMascotaClienteIdClienteOrderByFechaHoraInicioAscIdCitaAsc(clienteAna.getIdCliente()))
                .extracting(Cita::getIdCita)
                .containsExactly(citaAnaTemprano.getIdCita(), citaAnaTarde.getIdCita());

        assertThat(citaRepository.findByVeterinarioIdPersonalOrderByFechaHoraInicioAscIdCitaAsc(vetLaura.getIdPersonal()))
                .extracting(Cita::getIdCita)
                .containsExactly(citaBeto.getIdCita(), citaAnaTarde.getIdCita());

        assertThat(citaRepository.findByMascotaIdMascotaOrderByFechaHoraInicioAscIdCitaAsc(mascotaMichi.getIdMascota()))
                .extracting(Cita::getIdCita)
                .containsExactly(citaBeto.getIdCita());
    }

    @Test
    void detectaTraslapesDeConsultorioIgnorandoCanceladaNoShowYPropiaCita() {
        // Cita activa en Consultorio 1 de 10:00 a 10:30
        Cita activa = guardarCita(mascotaFirulais, vetLaura, consultorio1,
                DIA_PRUEBA.atTime(10, 0), DIA_PRUEBA.atTime(10, 30), EstadoCita.PENDIENTE, null, null);

        // Citas liberadoras en Consultorio 2 de 12:00 a 12:30 (CANCELADA y NO_SHOW)
        guardarCita(mascotaMichi, vetCarlos, consultorio2,
                DIA_PRUEBA.atTime(12, 0), DIA_PRUEBA.atTime(12, 30), EstadoCita.CANCELADA, null, "Cancelada");
        guardarCita(mascotaFirulais, vetLaura, consultorio2,
                DIA_PRUEBA.atTime(12, 0), DIA_PRUEBA.atTime(12, 30), EstadoCita.NO_SHOW, null, null);

        Integer idC1 = consultorio1.getIdConsultorio();
        Integer idC2 = consultorio2.getIdConsultorio();

        // Se traslapa con 10:15-10:45 y 09:45-10:15
        assertThat(citaRepository.existsByConsultorioIdConsultorioAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                idC1, ESTADOS_LIBERAN_HORARIO, DIA_PRUEBA.atTime(10, 45), DIA_PRUEBA.atTime(10, 15))).isTrue();
        assertThat(citaRepository.existsByConsultorioIdConsultorioAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                idC1, ESTADOS_LIBERAN_HORARIO, DIA_PRUEBA.atTime(10, 15), DIA_PRUEBA.atTime(9, 45))).isTrue();

        // Citas consecutivas (09:30-10:00 y 10:30-11:00) no se traslapan
        assertThat(citaRepository.existsByConsultorioIdConsultorioAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                idC1, ESTADOS_LIBERAN_HORARIO, DIA_PRUEBA.atTime(10, 0), DIA_PRUEBA.atTime(9, 30))).isFalse();
        assertThat(citaRepository.existsByConsultorioIdConsultorioAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                idC1, ESTADOS_LIBERAN_HORARIO, DIA_PRUEBA.atTime(11, 0), DIA_PRUEBA.atTime(10, 30))).isFalse();

        // Excluyendo el ID de la propia cita, no choca consigo misma
        assertThat(citaRepository.existsByConsultorioIdConsultorioAndEstadoNotInAndIdCitaNotAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                idC1, ESTADOS_LIBERAN_HORARIO, activa.getIdCita(), DIA_PRUEBA.atTime(10, 30), DIA_PRUEBA.atTime(10, 0))).isFalse();

        // CANCELADA y NO_SHOW liberan el Consultorio 2 de 12:00 a 12:30
        assertThat(citaRepository.existsByConsultorioIdConsultorioAndEstadoNotInAndFechaHoraInicioLessThanAndFechaHoraFinGreaterThan(
                idC2, ESTADOS_LIBERAN_HORARIO, DIA_PRUEBA.atTime(12, 30), DIA_PRUEBA.atTime(12, 0))).isFalse();
    }

    @Test
    void verificaExclusividadEnAtencionParaVeterinarioYConsultorio() {
        Cita enAtencion = guardarCita(mascotaFirulais, vetLaura, consultorio1,
                DIA_PRUEBA.atTime(10, 0), DIA_PRUEBA.atTime(10, 30), EstadoCita.EN_ATENCION, DIA_PRUEBA.atTime(9, 50), null);
        Cita otraCita = guardarCita(mascotaMichi, vetLaura, consultorio1,
                DIA_PRUEBA.atTime(11, 0), DIA_PRUEBA.atTime(11, 30), EstadoCita.EN_SALA_ESPERA, DIA_PRUEBA.atTime(10, 50), null);

        // Desde otra cita se detecta ocupado tanto el veterinario como el consultorio
        assertThat(citaRepository.existsByVeterinarioIdPersonalAndEstadoAndIdCitaNot(
                vetLaura.getIdPersonal(), EstadoCita.EN_ATENCION, otraCita.getIdCita())).isTrue();
        assertThat(citaRepository.existsByConsultorioIdConsultorioAndEstadoAndIdCitaNot(
                consultorio1.getIdConsultorio(), EstadoCita.EN_ATENCION, otraCita.getIdCita())).isTrue();

        // Excluyendo la propia cita en atención, no hay conflicto
        assertThat(citaRepository.existsByVeterinarioIdPersonalAndEstadoAndIdCitaNot(
                vetLaura.getIdPersonal(), EstadoCita.EN_ATENCION, enAtencion.getIdCita())).isFalse();
        assertThat(citaRepository.existsByConsultorioIdConsultorioAndEstadoAndIdCitaNot(
                consultorio1.getIdConsultorio(), EstadoCita.EN_ATENCION, enAtencion.getIdCita())).isFalse();
    }

    @Test
    void findWithLockByIdCitaObtieneLaCitaConBloqueoPesimistaSinErrorEnPostgresql() {
        // Cita sin consultorio (null) para comprobar que FOR UPDATE no falla por OUTER JOIN
        Cita sinConsultorio = guardarCita(mascotaFirulais, vetLaura, null,
                DIA_PRUEBA.atTime(14, 0), DIA_PRUEBA.atTime(14, 30), EstadoCita.PENDIENTE, null, null);
        entityManager.clear();

        Cita bloqueada = citaRepository.findWithLockByIdCita(sinConsultorio.getIdCita()).orElseThrow();
        assertThat(bloqueada.getIdCita()).isEqualTo(sinConsultorio.getIdCita());
        assertThat(bloqueada.getConsultorio()).isNull();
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

    private Personal guardarVeterinario(String correo, String nombre, String apellidos, String cedula) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo)
                .passwordHash("$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000")
                .rol(Rol.VETERINARIO)
                .build());
        return personalRepository.saveAndFlush(Personal.builder()
                .usuario(usuario)
                .nombre(nombre)
                .apellidos(apellidos)
                .telefono("5552223333")
                .cedulaProfesional(cedula)
                .build());
    }

    private Cita guardarCita(
            Mascota mascota,
            Personal veterinario,
            Consultorio consultorio,
            LocalDateTime inicio,
            LocalDateTime fin,
            EstadoCita estado,
            LocalDateTime horaLlegada,
            String motivoCancelacion) {
        return citaRepository.saveAndFlush(Cita.builder()
                .mascota(mascota)
                .servicio(servicioConsulta)
                .veterinario(veterinario)
                .consultorio(consultorio)
                .fechaHoraInicio(inicio)
                .fechaHoraFin(fin)
                .costoEstimado(new BigDecimal("350.00"))
                .estado(estado)
                .horaLlegada(horaLlegada)
                .motivoCancelacion(motivoCancelacion)
                .build());
    }
}
