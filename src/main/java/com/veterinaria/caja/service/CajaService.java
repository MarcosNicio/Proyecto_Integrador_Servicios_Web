package com.veterinaria.caja.service;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.caja.dto.AgregarDetalleOrdenRequestDTO;
import com.veterinaria.caja.dto.CrearOrdenTiendaRequestDTO;
import com.veterinaria.caja.dto.CrearPreCuentaConsultaDTO;
import com.veterinaria.caja.dto.ItemPreCuentaDTO;
import com.veterinaria.caja.dto.OrdenCobroResponseDTO;
import com.veterinaria.caja.entity.EstadoOrden;
import com.veterinaria.caja.entity.OrdenCobro;
import com.veterinaria.caja.entity.OrdenDetalle;
import com.veterinaria.caja.entity.TipoItemOrden;
import com.veterinaria.caja.repository.OrdenCobroRepository;
import com.veterinaria.caja.repository.PagoRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ConflictException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.personal.entity.Personal;
import com.veterinaria.personal.repository.PersonalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

// Servicio de logica de negocio para la creacion de ordenes de cobro y gestion de detalles en caja.
// Expone el contrato transaccional del Puente con Caja (crearPreCuentaDesdeConsulta) para ExpedienteService,
// la creacion de ventas directas de mostrador y la edicion de renglones mientras la orden siga en PENDIENTE_COBRO.
@Service
@RequiredArgsConstructor
public class CajaService {

    // Estados de cita validos para originar una pre-cuenta clinica desde consulta
    private static final Set<EstadoCita> ESTADOS_CITA_PERMITIDOS_PRECUENTA =
            EnumSet.of(EstadoCita.EN_ATENCION, EstadoCita.COMPLETADA);

    // Repositorio JPA de ordenes de cobro con EntityGraph y bloqueo pesimista
    private final OrdenCobroRepository ordenCobroRepository;

    // Repositorio JPA de pagos para bloquear cambios en ordenes que ya recibieron abonos
    private final PagoRepository pagoRepository;

    // Repositorio JPA de citas para obtener cliente, mascota y veterinario en pre-cuentas
    private final CitaRepository citaRepository;

    // Repositorio JPA de clientes para validar el titular en ventas directas de tienda
    private final ClienteRepository clienteRepository;

    // Repositorio JPA de personal para resolver el perfil de cajero desde el token JWT
    private final PersonalRepository personalRepository;

    // Componente encargado de snapshots de precios, validacion de stock acumulado y calculo de IVA/totales
    private final OrdenCobroCalculador ordenCobroCalculador;

    // Componente encargado de mapear entidades de caja hacia sus DTOs de respuesta
    private final CajaMapper cajaMapper;

    // Crea una pre-cuenta en estado PENDIENTE_COBRO a partir de una cita atendida (contrato del Puente con Caja).
    // Corre con propagacion REQUIRED para participar en la misma transaccion cuando ExpedienteService cierra una consulta SOAP.
    @Transactional
    public OrdenCobroResponseDTO crearPreCuentaDesdeConsulta(CrearPreCuentaConsultaDTO dto) {
        if (dto == null || dto.getIdCita() == null) {
            throw new BusinessException("El identificador de la cita es obligatorio para crear la pre-cuenta");
        }
        if (dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new BusinessException("La pre-cuenta debe contener al menos un item");
        }

        Cita cita = citaRepository.findByIdCita(dto.getIdCita())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontro la cita con ID: " + dto.getIdCita()));

        if (!ESTADOS_CITA_PERMITIDOS_PRECUENTA.contains(cita.getEstado())) {
            throw new ConflictException(
                    "Solo se puede crear una pre-cuenta para citas en estado EN_ATENCION o COMPLETADA; estado actual: "
                            + cita.getEstado());
        }

        if (ordenCobroRepository.existsByCitaIdCitaAndEstadoNot(cita.getIdCita(), EstadoOrden.CANCELADA)) {
            throw new ConflictException(
                    "Ya existe una orden de cobro activa o pagada para la cita con ID: " + cita.getIdCita());
        }

        OrdenCobro orden = OrdenCobro.builder()
                .cita(cita)
                .cliente(cita.getMascota().getCliente())
                .veterinario(cita.getVeterinario())
                .cajero(null)
                .estado(EstadoOrden.PENDIENTE_COBRO)
                .build();

        for (ItemPreCuentaDTO item : dto.getItems()) {
            OrdenDetalle detalle = ordenCobroCalculador.construirDetallePreCuenta(item, cita);
            orden.agregarDetalle(detalle);
        }

        ordenCobroCalculador.recalcularTotales(orden);
        OrdenCobro ordenGuardada = ordenCobroRepository.saveAndFlush(orden);
        return cajaMapper.mapearAOrdenResponseDTO(ordenGuardada, List.of());
    }

    // Crea una orden de venta directa de tienda en mostrador (id_cita = null, id_veterinario = null).
    // Valida cliente, productos activos y stock acumulado disponible sin descontar inventario todavia.
    @Transactional
    public OrdenCobroResponseDTO crearOrdenTienda(CrearOrdenTiendaRequestDTO dto, Authentication auth) {
        if (dto == null || dto.getIdCliente() == null) {
            throw new BusinessException("El identificador del cliente es obligatorio para crear la orden de tienda");
        }
        if (dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new BusinessException("La orden de tienda debe incluir al menos un producto");
        }

        Cliente cliente = clienteRepository.findById(dto.getIdCliente())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontro el cliente con ID: " + dto.getIdCliente()));

        Personal cajero = resolverCajeroOpcional(auth);

        OrdenCobro orden = OrdenCobro.builder()
                .cita(null)
                .cliente(cliente)
                .veterinario(null)
                .cajero(cajero)
                .estado(EstadoOrden.PENDIENTE_COBRO)
                .build();

        for (CrearOrdenTiendaRequestDTO.ItemTiendaDTO item : dto.getItems()) {
            OrdenDetalle detalle = ordenCobroCalculador.construirDetalleTienda(item);
            orden.agregarDetalle(detalle);
        }

        ordenCobroCalculador.validarStockAcumuladoProductosTienda(orden);
        ordenCobroCalculador.recalcularTotales(orden);
        OrdenCobro ordenGuardada = ordenCobroRepository.saveAndFlush(orden);
        return cajaMapper.mapearAOrdenResponseDTO(ordenGuardada, List.of());
    }

    // Agrega un nuevo renglon a una orden PENDIENTE_COBRO sin pagos previos usando bloqueo pesimista,
    // valida stock si es PRODUCTO_TIENDA y recalcula los totales de la cabecera.
    @Transactional
    public OrdenCobroResponseDTO agregarDetalle(Integer idOrden, AgregarDetalleOrdenRequestDTO dto) {
        if (dto == null || dto.getTipoItem() == null) {
            throw new BusinessException("El tipo de item es obligatorio para agregar un detalle");
        }

        OrdenCobro orden = buscarOrdenConBloqueoOError(idOrden);
        validarOrdenEditable(orden);

        OrdenDetalle nuevoDetalle = ordenCobroCalculador.construirDetalleGenerico(
                dto.getTipoItem(),
                dto.getIdServicio(),
                dto.getIdProducto(),
                dto.getCantidad(),
                orden.getCita()
        );

        orden.agregarDetalle(nuevoDetalle);

        if (dto.getTipoItem() == TipoItemOrden.PRODUCTO_TIENDA) {
            ordenCobroCalculador.validarStockAcumuladoProductosTienda(orden);
        }

        ordenCobroCalculador.recalcularTotales(orden);
        OrdenCobro ordenActualizada = ordenCobroRepository.saveAndFlush(orden);
        return cajaMapper.mapearAOrdenResponseDTO(ordenActualizada, List.of());
    }

    // Elimina un renglon especifico de una orden PENDIENTE_COBRO sin pagos previos usando bloqueo pesimista,
    // impidiendo dejar la orden vacia y recalculando subtotal, impuestos y total.
    @Transactional
    public OrdenCobroResponseDTO eliminarDetalle(Integer idOrden, Integer idDetalle) {
        OrdenCobro orden = buscarOrdenConBloqueoOError(idOrden);
        validarOrdenEditable(orden);

        OrdenDetalle detalleObjetivo = orden.getDetalles().stream()
                .filter(d -> idDetalle != null && idDetalle.equals(d.getIdDetalle()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontro el detalle con ID " + idDetalle + " en la orden con ID: " + idOrden));

        if (orden.getDetalles().size() <= 1) {
            throw new BusinessException(
                    "No se puede eliminar el ultimo detalle de la orden; para anularla utiliza la cancelacion de orden");
        }

        orden.eliminarDetalle(detalleObjetivo);
        ordenCobroCalculador.recalcularTotales(orden);
        OrdenCobro ordenActualizada = ordenCobroRepository.saveAndFlush(orden);
        return cajaMapper.mapearAOrdenResponseDTO(ordenActualizada, List.of());
    }

    // METODOS AUXILIARES PRIVADOS

    // Obtiene una orden con bloqueo pesimista de escritura (SELECT ... FOR UPDATE) o lanza 404 si no existe.
    private OrdenCobro buscarOrdenConBloqueoOError(Integer idOrden) {
        return ordenCobroRepository.findWithLockByIdOrden(idOrden)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontro la orden de cobro con ID: " + idOrden));
    }

    // Valida que la orden este en PENDIENTE_COBRO y sin pagos registrados antes de modificar sus renglones.
    private void validarOrdenEditable(OrdenCobro orden) {
        if (orden.getEstado() != EstadoOrden.PENDIENTE_COBRO) {
            throw new ConflictException(
                    "No se pueden modificar detalles de una orden en estado " + orden.getEstado());
        }
        if (pagoRepository.existsByOrdenIdOrden(orden.getIdOrden())) {
            throw new ConflictException(
                    "No se pueden modificar los detalles de la orden #" + orden.getIdOrden()
                            + " porque ya tiene pagos registrados");
        }
    }

    // Resuelve el perfil de personal (cajero) del usuario autenticado; retorna null si es un ADMIN sin perfil en PERSONAL.
    private Personal resolverCajeroOpcional(Authentication auth) {
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            return null;
        }
        return personalRepository.findByUsuarioCorreo(auth.getName()).orElse(null);
    }
}
