package com.veterinaria.expediente.service;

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
import com.veterinaria.common.exception.ConflictException;
import com.veterinaria.expediente.dto.ConsultaSoapRequestDTO;
import com.veterinaria.expediente.dto.ConsultaSoapRequestDTO.AplicacionRequest;
import com.veterinaria.expediente.dto.ConsultaSoapRequestDTO.InsumoRequest;
import com.veterinaria.expediente.dto.ConsultaSoapRequestDTO.RecetaRequest;
import com.veterinaria.expediente.entity.TipoAplicacion;
import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.inventario.entity.TipoProducto;
import com.veterinaria.inventario.repository.InventarioProductoRepository;
import com.veterinaria.personal.entity.Personal;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// Comprueba con transacciones REALES que guardar la consulta es todo o nada: si un insumo no tiene stock,
// no queda ni la consulta, ni la receta, ni el carnet, ni el descuento de los insumos anteriores, ni la orden de
// cobro, y la cita sigue EN_ATENCION. Sus datos usan el sufijo "@soap.atom.test" y los borra antes y después.
@SpringBootTest
class ConsultaSoapAtomicidadTest {

    private static final String SUFIJO = "@soap.atom.test";
    private static final String HASH = "$2a$10$hashDePruebaNoSeUsaParaIniciarSesion000000000000000";

    @Autowired private ConsultaSoapService consultaService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private MascotaRepository mascotaRepository;
    @Autowired private CategoriaServicioRepository categoriaRepository;
    @Autowired private ServicioRepository servicioRepository;
    @Autowired private TipoConsultorioRepository tipoConsultorioRepository;
    @Autowired private CitaRepository citaRepository;
    @Autowired private InventarioProductoRepository productoRepository;

    private Cita cita;
    private Mascota mascota;
    private InventarioProducto conStock;
    private InventarioProducto sinStock;

    @BeforeEach
    void preparar() {
        limpiar();
        Usuario usuarioVet = usuarioRepository.saveAndFlush(Usuario.builder().correo("vet" + SUFIJO).passwordHash(HASH).rol(Rol.VETERINARIO).build());
        Personal vet = personalRepository.saveAndFlush(Personal.builder().usuario(usuarioVet).nombre("Prueba")
                .apellidos("Atomicidad").telefono("5552000000").cedulaProfesional("CED-ATOM").build());
        Usuario usuarioCliente = usuarioRepository.saveAndFlush(Usuario.builder().correo("cliente" + SUFIJO).passwordHash(HASH).rol(Rol.CLIENTE).build());
        Cliente cliente = clienteRepository.saveAndFlush(Cliente.builder().idUsuario(usuarioCliente.getIdUsuario())
                .nombre("Ana").apellidos("Atomicidad").telefono("5551000088").build());
        mascota = mascotaRepository.saveAndFlush(Mascota.builder().cliente(cliente).nombre("Firulais").especie("Perro")
                .sexo(SexoMascota.MACHO).pesoActualKg(new BigDecimal("10.00")).activo(true).build());
        Integer idTipo = tipoConsultorioRepository.findByNombreIgnoreCase("Consulta").orElseThrow().getIdTipoConsultorio();
        CategoriaServicio categoria = categoriaRepository.findByNombreIgnoreCase("Consulta General").orElseThrow();
        Servicio servicio = servicioRepository.saveAndFlush(Servicio.builder().categoria(categoria).idTipoConsultorio(idTipo)
                .nombre("Atomicidad Test").duracionMinutos(30).precioBase(new BigDecimal("400.00")).activo(true).build());
        LocalDateTime inicio = LocalDateTime.of(2031, 8, 5, 9, 0);
        cita = citaRepository.saveAndFlush(Cita.builder().mascota(mascota).servicio(servicio).veterinario(vet)
                .fechaHoraInicio(inicio).fechaHoraFin(inicio.plusMinutes(30)).costoEstimado(new BigDecimal("400.00"))
                .estado(EstadoCita.EN_ATENCION).build());
        conStock = guardarProducto("ATOM-1", 5);
        sinStock = guardarProducto("ATOM-2", 1);
    }

    @AfterEach
    void limpiar() {
        String ids = "SELECT m.id_mascota FROM mascotas m JOIN clientes c ON c.id_cliente = m.id_cliente "
                + "JOIN usuarios u ON u.id_usuario = c.id_usuario WHERE u.correo LIKE '%" + SUFIJO + "'";
        String citas = "SELECT id_cita FROM citas WHERE id_mascota IN (" + ids + ")";
        jdbc.update("DELETE FROM pagos WHERE id_orden IN (SELECT id_orden FROM ordenes_cobro WHERE id_cita IN (" + citas + "))");
        jdbc.update("DELETE FROM ordenes_cobro WHERE id_cita IN (" + citas + ")");
        jdbc.update("DELETE FROM carnet_vacunacion WHERE id_mascota IN (" + ids + ")");
        jdbc.update("DELETE FROM consultas_soap WHERE id_cita IN (" + citas + ")");
        jdbc.update("DELETE FROM movimientos_inventario WHERE id_producto IN (SELECT id_producto FROM inventario_productos WHERE sku LIKE 'ATOM-%')");
        jdbc.update("DELETE FROM citas WHERE id_mascota IN (" + ids + ")");
        jdbc.update("DELETE FROM mascotas WHERE id_mascota IN (" + ids + ")");
        jdbc.update("DELETE FROM clientes WHERE id_usuario IN (SELECT id_usuario FROM usuarios WHERE correo LIKE '%" + SUFIJO + "')");
        jdbc.update("DELETE FROM usuarios WHERE correo LIKE '%" + SUFIJO + "'");
        jdbc.update("DELETE FROM servicios WHERE nombre = 'Atomicidad Test'");
        jdbc.update("DELETE FROM inventario_productos WHERE sku LIKE 'ATOM-%'");
    }

    @Test
    void siUnInsumoNoTieneStockNoSeGuardaNadaDeLaConsulta() {
        ConsultaSoapRequestDTO dto = new ConsultaSoapRequestDTO(cita.getIdCita(), "Vómito", new BigDecimal("15.00"),
                null, null, null, "Gastroenteritis", "Dieta",
                new RecetaRequest("Metronidazol", null),
                List.of(new InsumoRequest(conStock.getIdProducto(), 2), new InsumoRequest(sinStock.getIdProducto(), 3)),
                List.of(new AplicacionRequest(TipoAplicacion.VACUNA, "Rabia", "L-1", null, LocalDate.now().plusYears(1))));
        UsernamePasswordAuthenticationToken admin = UsernamePasswordAuthenticationToken.authenticated(
                "admin@veterinaria.com", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        assertThrows(ConflictException.class, () -> consultaService.guardar(dto, admin));

        assertEquals("EN_ATENCION", jdbc.queryForObject("SELECT estado FROM citas WHERE id_cita = ?", String.class, cita.getIdCita()));
        assertEquals(0, count("SELECT count(*) FROM consultas_soap WHERE id_cita = ?", cita.getIdCita()));
        assertEquals(0, count("SELECT count(*) FROM recetas_medicas r JOIN consultas_soap c ON c.id_consulta = r.id_consulta WHERE c.id_cita = ?", cita.getIdCita()));
        assertEquals(0, count("SELECT count(*) FROM carnet_vacunacion WHERE id_mascota = ?", mascota.getIdMascota()));
        assertEquals(0, count("SELECT count(*) FROM ordenes_cobro WHERE id_cita = ?", cita.getIdCita()));
        assertEquals(0, count("SELECT count(*) FROM movimientos_inventario WHERE id_producto = ?", conStock.getIdProducto()));
        assertEquals(5, count("SELECT stock_actual FROM inventario_productos WHERE id_producto = ?", conStock.getIdProducto()));
        assertEquals(1, count("SELECT stock_actual FROM inventario_productos WHERE id_producto = ?", sinStock.getIdProducto()));
        assertEquals(0, new BigDecimal("10.00").compareTo(jdbc.queryForObject(
                "SELECT peso_actual_kg FROM mascotas WHERE id_mascota = ?", BigDecimal.class, mascota.getIdMascota())));
    }

    private int count(String sql, Object arg) {
        return jdbc.queryForObject(sql, Integer.class, arg);
    }

    private InventarioProducto guardarProducto(String sku, int stock) {
        return productoRepository.saveAndFlush(InventarioProducto.builder().sku(sku).nombre("Producto " + sku)
                .tipo(TipoProducto.INSUMO_CLINICO).unidadMedida("pieza").precioUnitario(new BigDecimal("50.00"))
                .stockActual(stock).stockMinimo(1).activo(true).build());
    }
}
