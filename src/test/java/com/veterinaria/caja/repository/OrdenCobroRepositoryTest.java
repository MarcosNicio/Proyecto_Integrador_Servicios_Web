package com.veterinaria.caja.repository;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.caja.entity.EstadoOrden;
import com.veterinaria.caja.entity.MetodoPago;
import com.veterinaria.caja.entity.OrdenCobro;
import com.veterinaria.caja.entity.OrdenDetalle;
import com.veterinaria.caja.entity.Pago;
import com.veterinaria.caja.entity.TipoItemOrden;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Pruebas de las entidades OrdenCobro, OrdenDetalle y Pago junto con sus repositorios JPA contra PostgreSQL real.
// Confirmar que el contexto arranca valida que el mapeo JPA coincide con ORDENES_COBRO, ORDEN_DETALLES y PAGOS
// bajo spring.jpa.hibernate.ddl-auto=validate, ademas de verificar CHECK constraints, @EntityGraph y PESSIMISTIC_WRITE.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class OrdenCobroRepositoryTest {

    // Dia futuro fijo para aislar las consultas por rango de fechas respecto a datos existentes en la base
    private static final LocalDate DIA_PRUEBA = LocalDate.of(2032, 6, 20);

    @Autowired
    private OrdenCobroRepository ordenCobroRepository;

    @Autowired
    private OrdenDetalleRepository ordenDetalleRepository;

    @Autowired
    private PagoRepository pagoRepository;

    @Autowired
    private CitaRepository citaRepository;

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
    private EntityManager entityManager;

    // Datos base preparados antes de cada prueba (se revierten automaticamente por rollback)
    private Cliente clienteAna;
    private Cliente clienteBeto;
    private Mascota mascotaFirulais;
    private Personal vetLaura;
    private Personal cajeroCarlos;
    private Servicio servicioConsulta;
    private InventarioProducto productoTienda;
    private InventarioProducto productoInsumo;
    private Cita citaAtendida;

    @BeforeEach
    void prepararDatosBase() {
        clienteAna = guardarCliente("ana.caja.repo@correo.com", "Ana", "Lopez", "5552220001");
        clienteBeto = guardarCliente("beto.caja.repo@correo.com", "Beto", "Perez", "5552220002");

        mascotaFirulais = mascotaRepository.saveAndFlush(Mascota.builder()
                .cliente(clienteAna)
                .nombre("Firulais")
                .especie("Perro")
                .raza("Mestizo")
                .pesoActualKg(new BigDecimal("14.50"))
                .sexo(SexoMascota.MACHO)
                .esterilizado(true)
                .activo(true)
                .build());

        vetLaura = guardarPersonal("laura.caja.repo@veterinaria.com", Rol.VETERINARIO, "Laura", "Zamora", "CED-CAJA-01");
        cajeroCarlos = guardarPersonal("carlos.caja.repo@veterinaria.com", Rol.CAJERO, "Carlos", "Mendez", null);

        CategoriaServicio categoria = categoriaServicioRepository
                .findByNombreIgnoreCase("Consulta General")
                .orElseThrow();

        servicioConsulta = servicioRepository.saveAndFlush(Servicio.builder()
                .categoria(categoria)
                .nombre("Consulta Caja Repo Test")
                .duracionMinutos(30)
                .precioBase(new BigDecimal("350.00"))
                .activo(true)
                .build());

        productoTienda = inventarioProductoRepository.saveAndFlush(InventarioProducto.builder()
                .sku("SKU-CAJA-REPO-TIENDA")
                .nombre("Croquetas Premium 2kg")
                .tipo(TipoProducto.TIENDA)
                .unidadMedida("bolsa")
                .precioUnitario(new BigDecimal("250.00"))
                .stockActual(15)
                .stockMinimo(3)
                .activo(true)
                .build());

        productoInsumo = inventarioProductoRepository.saveAndFlush(InventarioProducto.builder()
                .sku("SKU-CAJA-REPO-INSUMO")
                .nombre("Jeringa 5ml")
                .tipo(TipoProducto.INSUMO_CLINICO)
                .unidadMedida("pieza")
                .precioUnitario(new BigDecimal("25.00"))
                .stockActual(50)
                .stockMinimo(10)
                .activo(true)
                .build());

        citaAtendida = citaRepository.saveAndFlush(Cita.builder()
                .mascota(mascotaFirulais)
                .servicio(servicioConsulta)
                .veterinario(vetLaura)
                .fechaHoraInicio(DIA_PRUEBA.atTime(10, 0))
                .fechaHoraFin(DIA_PRUEBA.atTime(10, 30))
                .costoEstimado(new BigDecimal("350.00"))
                .estado(EstadoCita.COMPLETADA)
                .build());
    }

    // Verifica defaults de @PrePersist, cascada de detalles, orphanRemoval y carga completa via @EntityGraph.
    @Test
    void guardarOrdenAplicaPrePersistCascadaYEntityGraphCompleto() {
        OrdenCobro orden = OrdenCobro.builder()
                .cita(citaAtendida)
                .cliente(clienteAna)
                .veterinario(vetLaura)
                .cajero(cajeroCarlos)
                .estado(null)
                .subtotal(new BigDecimal("375.00"))
                .impuestos(new BigDecimal("60.00"))
                .total(new BigDecimal("435.00"))
                .build();

        orden.agregarDetalle(OrdenDetalle.builder()
                .tipoItem(TipoItemOrden.SERVICIO)
                .servicio(servicioConsulta)
                .descripcionSnapshot("Consulta Caja Repo Test")
                .cantidad(1)
                .precioUnitarioSnapshot(new BigDecimal("350.00"))
                .subtotal(new BigDecimal("350.00"))
                .build());

        orden.agregarDetalle(OrdenDetalle.builder()
                .tipoItem(TipoItemOrden.INSUMO_CLINICO)
                .producto(productoInsumo)
                .descripcionSnapshot("Jeringa 5ml")
                .cantidad(1)
                .precioUnitarioSnapshot(new BigDecimal("25.00"))
                .subtotal(new BigDecimal("25.00"))
                .build());

        OrdenCobro guardada = ordenCobroRepository.saveAndFlush(orden);

        assertThat(guardada.getIdOrden()).isNotNull();
        assertThat(guardada.getEstado()).isEqualTo(EstadoOrden.PENDIENTE_COBRO);
        assertThat(guardada.getFechaCreacion()).isNotNull();
        assertThat(guardada.getDetalles()).hasSize(2);

        entityManager.clear();

        OrdenCobro detalle = ordenCobroRepository.findDetalleByIdOrden(guardada.getIdOrden()).orElseThrow();
        assertThat(detalle.getCliente().getNombre()).isEqualTo("Ana");
        assertThat(detalle.getCita().getIdCita()).isEqualTo(citaAtendida.getIdCita());
        assertThat(detalle.getVeterinario().getNombre()).isEqualTo("Laura");
        assertThat(detalle.getCajero().getNombre()).isEqualTo("Carlos");
        assertThat(detalle.getDetalles()).hasSize(2);

        // Verifica consulta de OrdenDetalleRepository y eliminacion por orphanRemoval
        List<OrdenDetalle> renglones = ordenDetalleRepository
                .findByOrdenIdOrdenOrderByIdDetalleAsc(guardada.getIdOrden());
        assertThat(renglones).hasSize(2);
        assertThat(ordenDetalleRepository.countByOrdenIdOrden(guardada.getIdOrden())).isEqualTo(2);
        assertThat(ordenDetalleRepository.findByIdDetalleAndOrdenIdOrden(
                renglones.get(0).getIdDetalle(), guardada.getIdOrden())).isPresent();

        detalle.eliminarDetalle(detalle.getDetalles().get(1));
        ordenCobroRepository.saveAndFlush(detalle);
        assertThat(ordenDetalleRepository.countByOrdenIdOrden(guardada.getIdOrden())).isEqualTo(1);
    }

    // Verifica que PostgreSQL aplica chk_orden_montos rechazando montos negativos en ORDENES_COBRO.
    @Test
    void laBaseRechazaMontosNegativosEnOrdenCobro() {
        OrdenCobro ordenInvalida = OrdenCobro.builder()
                .cliente(clienteAna)
                .subtotal(new BigDecimal("-10.00"))
                .impuestos(new BigDecimal("0.00"))
                .total(new BigDecimal("0.00"))
                .build();

        assertThatThrownBy(() -> ordenCobroRepository.saveAndFlush(ordenInvalida))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // Verifica que PostgreSQL aplica chk_detalle_montos rechazando cantidad <= 0 en ORDEN_DETALLES.
    @Test
    void laBaseRechazaCantidadCeroONegativaEnOrdenDetalle() {
        OrdenCobro orden = guardarOrdenTiendaSimple(clienteAna, DIA_PRUEBA.atTime(11, 0), EstadoOrden.PENDIENTE_COBRO);

        OrdenDetalle detalleInvalido = OrdenDetalle.builder()
                .orden(orden)
                .tipoItem(TipoItemOrden.PRODUCTO_TIENDA)
                .producto(productoTienda)
                .descripcionSnapshot("Croquetas Premium 2kg")
                .cantidad(0)
                .precioUnitarioSnapshot(new BigDecimal("250.00"))
                .subtotal(BigDecimal.ZERO)
                .build();

        assertThatThrownBy(() -> ordenDetalleRepository.saveAndFlush(detalleInvalido))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // Verifica que PostgreSQL aplica chk_detalle_item exigiendo id_servicio o id_producto segun tipo_item.
    @Test
    void laBaseRechazaDetalleSinReferenciaAcordeAlTipoItem() {
        OrdenCobro orden = guardarOrdenTiendaSimple(clienteAna, DIA_PRUEBA.atTime(11, 15), EstadoOrden.PENDIENTE_COBRO);

        OrdenDetalle servicioSinId = OrdenDetalle.builder()
                .orden(orden)
                .tipoItem(TipoItemOrden.SERVICIO)
                .servicio(null)
                .producto(productoTienda)
                .descripcionSnapshot("Servicio invalido sin FK")
                .cantidad(1)
                .precioUnitarioSnapshot(new BigDecimal("100.00"))
                .subtotal(new BigDecimal("100.00"))
                .build();

        assertThatThrownBy(() -> ordenDetalleRepository.saveAndFlush(servicioSinId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // Verifica chk_pago_monto rechazando pagos con monto menor o igual a 0 en PAGOS.
    @Test
    void laBaseRechazaMontoPagoCeroONegativo() {
        OrdenCobro orden = guardarOrdenTiendaSimple(clienteAna, DIA_PRUEBA.atTime(12, 0), EstadoOrden.PENDIENTE_COBRO);

        Pago pagoMontoCero = Pago.builder()
                .orden(orden)
                .metodoPago(MetodoPago.EFECTIVO)
                .monto(BigDecimal.ZERO)
                .folioRecibo("REC-REPO-TEST-CERO")
                .build();

        assertThatThrownBy(() -> pagoRepository.saveAndFlush(pagoMontoCero))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // Verifica el default de fechaPago en @PrePersist y la restriccion UNIQUE sobre folio_recibo en PAGOS.
    @Test
    void laBaseAsignaFechaPagoYRechazaFolioReciboDuplicado() {
        OrdenCobro orden = guardarOrdenTiendaSimple(clienteAna, DIA_PRUEBA.atTime(12, 15), EstadoOrden.PENDIENTE_COBRO);

        Pago primerPago = pagoRepository.saveAndFlush(Pago.builder()
                .orden(orden)
                .metodoPago(MetodoPago.EFECTIVO)
                .monto(new BigDecimal("100.00"))
                .folioRecibo("REC-REPO-TEST-UNICO")
                .build());

        assertThat(primerPago.getIdPago()).isNotNull();
        assertThat(primerPago.getFechaPago()).isNotNull();

        Pago folioDuplicado = Pago.builder()
                .orden(orden)
                .metodoPago(MetodoPago.TARJETA)
                .monto(new BigDecimal("50.00"))
                .folioRecibo("REC-REPO-TEST-UNICO")
                .build();

        assertThatThrownBy(() -> pagoRepository.saveAndFlush(folioDuplicado))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // Verifica unicidad logica por cita (existsByCitaIdCitaAndEstadoNot) permitiendo reemision si la previa fue CANCELADA.
    @Test
    void validaUnicidadLogicaPorCitaYPermiteReemisionTrasCancelacion() {
        assertThat(ordenCobroRepository.existsByCitaIdCitaAndEstadoNot(
                citaAtendida.getIdCita(), EstadoOrden.CANCELADA)).isFalse();

        OrdenCobro orden = ordenCobroRepository.saveAndFlush(OrdenCobro.builder()
                .cita(citaAtendida)
                .cliente(clienteAna)
                .veterinario(vetLaura)
                .estado(EstadoOrden.PENDIENTE_COBRO)
                .subtotal(new BigDecimal("350.00"))
                .impuestos(new BigDecimal("56.00"))
                .total(new BigDecimal("406.00"))
                .build());

        assertThat(ordenCobroRepository.existsByCitaIdCitaAndEstadoNot(
                citaAtendida.getIdCita(), EstadoOrden.CANCELADA)).isTrue();

        orden.setEstado(EstadoOrden.CANCELADA);
        ordenCobroRepository.saveAndFlush(orden);

        assertThat(ordenCobroRepository.existsByCitaIdCitaAndEstadoNot(
                citaAtendida.getIdCita(), EstadoOrden.CANCELADA)).isFalse();
    }

    // Verifica findWithLockByIdOrden (PESSIMISTIC_WRITE) incluso cuando las FKs opcionales son null (venta de tienda).
    @Test
    void bloqueoPesimistaFuncionaSobreVentaDeTiendaConRelacionesOpcionalesEnNull() {
        OrdenCobro ventaTienda = guardarOrdenTiendaSimple(clienteAna, DIA_PRUEBA.atTime(13, 0), EstadoOrden.PENDIENTE_COBRO);
        entityManager.clear();

        OrdenCobro bloqueada = ordenCobroRepository.findWithLockByIdOrden(ventaTienda.getIdOrden()).orElseThrow();
        assertThat(bloqueada.getIdOrden()).isEqualTo(ventaTienda.getIdOrden());
        assertThat(bloqueada.getCita()).isNull();
        assertThat(bloqueada.getVeterinario()).isNull();
    }

    // Verifica consultas derivadas de OrdenCobroRepository y consultas de PagoRepository por orden, lote y rango de fechas.
    @Test
    void consultasDerivadasDeOrdenesYPagosPorRangoDeFechasFuncionanCorrectamente() {
        OrdenCobro ordenAna1 = guardarOrdenTiendaSimple(clienteAna, DIA_PRUEBA.atTime(9, 0), EstadoOrden.PAGADA);
        OrdenCobro ordenAna2 = guardarOrdenTiendaSimple(clienteAna, DIA_PRUEBA.atTime(14, 0), EstadoOrden.PENDIENTE_COBRO);
        OrdenCobro ordenBeto = guardarOrdenTiendaSimple(clienteBeto, DIA_PRUEBA.plusDays(1).atTime(10, 0), EstadoOrden.PENDIENTE_COBRO);

        Pago pago1 = pagoRepository.saveAndFlush(Pago.builder()
                .orden(ordenAna1)
                .metodoPago(MetodoPago.EFECTIVO)
                .monto(new BigDecimal("150.00"))
                .folioRecibo("REC-20320620-" + ordenAna1.getIdOrden() + "-1")
                .fechaPago(DIA_PRUEBA.atTime(9, 30))
                .build());

        Pago pago2 = pagoRepository.saveAndFlush(Pago.builder()
                .orden(ordenAna1)
                .metodoPago(MetodoPago.TARJETA)
                .monto(new BigDecimal("140.00"))
                .referenciaPago("AUTH-9901")
                .folioRecibo("REC-20320620-" + ordenAna1.getIdOrden() + "-2")
                .fechaPago(DIA_PRUEBA.atTime(9, 31))
                .build());

        Pago pagoDiaSiguiente = pagoRepository.saveAndFlush(Pago.builder()
                .orden(ordenBeto)
                .metodoPago(MetodoPago.TRANSFERENCIA)
                .monto(new BigDecimal("100.00"))
                .folioRecibo("REC-20320621-" + ordenBeto.getIdOrden() + "-1")
                .fechaPago(DIA_PRUEBA.plusDays(1).atTime(11, 0))
                .build());

        entityManager.clear();

        // Rango de ordenes del DIA_PRUEBA (ordenadas DESC: ordenAna2 primero, luego ordenAna1)
        List<OrdenCobro> ordenesDelDia = ordenCobroRepository
                .findByFechaCreacionGreaterThanEqualAndFechaCreacionLessThanOrderByFechaCreacionDescIdOrdenDesc(
                        DIA_PRUEBA.atStartOfDay(),
                        DIA_PRUEBA.plusDays(1).atStartOfDay()
                );
        assertThat(ordenesDelDia)
                .extracting(OrdenCobro::getIdOrden)
                .containsExactly(ordenAna2.getIdOrden(), ordenAna1.getIdOrden());

        // Historial por cliente (ordenadas DESC)
        List<OrdenCobro> ordenesAna = ordenCobroRepository
                .findByClienteIdClienteOrderByFechaCreacionDescIdOrdenDesc(clienteAna.getIdCliente());
        assertThat(ordenesAna)
                .extracting(OrdenCobro::getIdOrden)
                .containsExactly(ordenAna2.getIdOrden(), ordenAna1.getIdOrden());

        // Consultas de PagoRepository: por orden, existencia, conteo, folio, lote IN y rango diario
        assertThat(pagoRepository.existsByOrdenIdOrden(ordenAna1.getIdOrden())).isTrue();
        assertThat(pagoRepository.existsByOrdenIdOrden(ordenAna2.getIdOrden())).isFalse();
        assertThat(pagoRepository.countByOrdenIdOrden(ordenAna1.getIdOrden())).isEqualTo(2);
        assertThat(pagoRepository.findByFolioRecibo(pago2.getFolioRecibo())).isPresent();

        List<Pago> pagosEnLote = pagoRepository.findByOrdenIdOrdenInOrderByFechaPagoAscIdPagoAsc(
                List.of(ordenAna1.getIdOrden(), ordenBeto.getIdOrden()));
        assertThat(pagosEnLote)
                .extracting(Pago::getIdPago)
                .containsExactly(pago1.getIdPago(), pago2.getIdPago(), pagoDiaSiguiente.getIdPago());

        List<Pago> pagosDelDia = pagoRepository
                .findByFechaPagoGreaterThanEqualAndFechaPagoLessThanOrderByFechaPagoAscIdPagoAsc(
                        DIA_PRUEBA.atStartOfDay(),
                        DIA_PRUEBA.plusDays(1).atStartOfDay()
                );
        assertThat(pagosDelDia)
                .extracting(Pago::getIdPago)
                .containsExactly(pago1.getIdPago(), pago2.getIdPago());
    }

    // METODOS AUXILIARES DE PREPARACION DE DATOS

    // Crea y persiste una orden de tienda basica con un detalle de PRODUCTO_TIENDA en la fecha indicada.
    private OrdenCobro guardarOrdenTiendaSimple(Cliente cliente, LocalDateTime fechaCreacion, EstadoOrden estado) {
        OrdenCobro orden = OrdenCobro.builder()
                .cliente(cliente)
                .estado(estado)
                .subtotal(new BigDecimal("250.00"))
                .impuestos(new BigDecimal("40.00"))
                .total(new BigDecimal("290.00"))
                .fechaCreacion(fechaCreacion)
                .build();

        orden.agregarDetalle(OrdenDetalle.builder()
                .tipoItem(TipoItemOrden.PRODUCTO_TIENDA)
                .producto(productoTienda)
                .descripcionSnapshot("Croquetas Premium 2kg")
                .cantidad(1)
                .precioUnitarioSnapshot(new BigDecimal("250.00"))
                .subtotal(new BigDecimal("250.00"))
                .build());

        return ordenCobroRepository.saveAndFlush(orden);
    }

    // Crea y persiste un usuario con rol CLIENTE y su perfil asociado en CLIENTES.
    private Cliente guardarCliente(String correo, String nombre, String apellidos, String telefono) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo)
                .passwordHash("$2a$10$hashDePruebaParaTestsDeCajaRepo1234567890123456789012")
                .rol(Rol.CLIENTE)
                .activo(true)
                .build());

        return clienteRepository.saveAndFlush(Cliente.builder()
                .idUsuario(usuario.getIdUsuario())
                .nombre(nombre)
                .apellidos(apellidos)
                .telefono(telefono)
                .build());
    }

    // Crea y persiste un usuario empleado (VETERINARIO o CAJERO) y su perfil en PERSONAL.
    private Personal guardarPersonal(String correo, Rol rol, String nombre, String apellidos, String cedula) {
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
                .correo(correo)
                .passwordHash("$2a$10$hashDePruebaParaTestsDeCajaRepo1234567890123456789012")
                .rol(rol)
                .activo(true)
                .build());

        return personalRepository.saveAndFlush(Personal.builder()
                .usuario(usuario)
                .nombre(nombre)
                .apellidos(apellidos)
                .telefono("5553330001")
                .cedulaProfesional(cedula)
                .build());
    }
}
