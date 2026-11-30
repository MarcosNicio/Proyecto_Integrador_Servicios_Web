package com.veterinaria.caja.service;

import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.caja.dto.OrdenCobroResponseDTO;
import com.veterinaria.caja.dto.ReciboPagoResponseDTO;
import com.veterinaria.caja.dto.ResumenCajaDiariaResponseDTO;
import com.veterinaria.caja.entity.EstadoOrden;
import com.veterinaria.caja.entity.MetodoPago;
import com.veterinaria.caja.entity.OrdenCobro;
import com.veterinaria.caja.entity.Pago;
import com.veterinaria.caja.repository.OrdenCobroRepository;
import com.veterinaria.caja.repository.PagoRepository;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.repository.ClienteRepository;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ConflictException;
import com.veterinaria.common.exception.ForbiddenException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// Servicio de logica de negocio de solo lectura para consultas de caja, historial del cliente,
// emision de comprobantes/recibos con control de pertenencia por rol y corte diario de ingresos.
@Service
@RequiredArgsConstructor
public class CajaConsultaService {

    // Mensaje estandar cuando un cliente intenta consultar una orden o recibo que pertenece a otro cliente
    public static final String MENSAJE_SIN_PERMISO_ORDEN =
            "No tienes permiso para acceder a las ordenes o recibos de otro cliente";

    // Repositorio JPA de ordenes de cobro con @EntityGraph para evitar consultas N+1
    private final OrdenCobroRepository ordenCobroRepository;

    // Repositorio JPA de pagos para cargar abonos en lote y calcular el resumen diario
    private final PagoRepository pagoRepository;

    // Repositorio JPA de usuarios para resolver la identidad y rol desde el token JWT
    private final UsuarioRepository usuarioRepository;

    // Repositorio JPA de clientes para resolver el perfil del usuario cuando el rol es CLIENTE
    private final ClienteRepository clienteRepository;

    // Componente encargado de mapear ordenes, detalles y pagos hacia sus DTOs de respuesta
    private final CajaMapper cajaMapper;

    // Lista ordenes de cobro aplicando filtros opcionales combinables (estado, cliente y rango de fechas).
    // Valida consistencia del rango desde <= hasta y carga los pagos en lote para evitar N+1.
    @Transactional(readOnly = true)
    public List<OrdenCobroResponseDTO> listarOrdenes(
            EstadoOrden estado,
            Integer idCliente,
            LocalDate desde,
            LocalDate hasta
    ) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new BusinessException("La fecha inicial 'desde' no puede ser posterior a la fecha final 'hasta'");
        }

        List<OrdenCobro> ordenesBase = consultarOrdenesBase(estado, idCliente, desde, hasta);

        LocalDateTime inicioDesde = (desde != null) ? desde.atStartOfDay() : null;
        LocalDateTime finHastaExclusivo = (hasta != null) ? hasta.plusDays(1).atStartOfDay() : null;

        List<OrdenCobro> ordenesFiltradas = ordenesBase.stream()
                .filter(o -> estado == null || o.getEstado() == estado)
                .filter(o -> idCliente == null || o.getCliente().getIdCliente().equals(idCliente))
                .filter(o -> inicioDesde == null || !o.getFechaCreacion().isBefore(inicioDesde))
                .filter(o -> finHastaExclusivo == null || o.getFechaCreacion().isBefore(finHastaExclusivo))
                .toList();

        return mapearListaOrdenesConPagos(ordenesFiltradas);
    }

    // Lista la bandeja de cuentas por cobrar (ordenes en estado PENDIENTE_COBRO) de la mas reciente a la mas antigua.
    @Transactional(readOnly = true)
    public List<OrdenCobroResponseDTO> listarOrdenesPendientes() {
        List<OrdenCobro> pendientes = ordenCobroRepository
                .findByEstadoOrderByFechaCreacionDescIdOrdenDesc(EstadoOrden.PENDIENTE_COBRO);
        return mapearListaOrdenesConPagos(pendientes);
    }

    // Lista el historial completo de ordenes y pagos del cliente autenticado, resuelto exclusivamente desde el JWT.
    @Transactional(readOnly = true)
    public List<OrdenCobroResponseDTO> listarMisOrdenes(Authentication auth) {
        Usuario usuario = obtenerUsuarioAutenticado(auth);
        if (usuario.getRol() != Rol.CLIENTE) {
            throw new ForbiddenException("Solo los usuarios con rol CLIENTE pueden consultar sus propias ordenes");
        }

        Cliente cliente = obtenerPerfilClienteOError(usuario);
        List<OrdenCobro> ordenes = ordenCobroRepository
                .findByClienteIdClienteOrderByFechaCreacionDescIdOrdenDesc(cliente.getIdCliente());
        return mapearListaOrdenesConPagos(ordenes);
    }

    // Obtiene el detalle completo de una orden por ID aplicando control de pertenencia cuando consulta un CLIENTE.
    @Transactional(readOnly = true)
    public OrdenCobroResponseDTO obtenerDetallePorId(Integer idOrden, Authentication auth) {
        OrdenCobro orden = buscarOrdenDetalleOError(idOrden);
        validarAccesoAOrden(orden, auth);

        List<Pago> pagos = pagoRepository.findByOrdenIdOrdenOrderByFechaPagoAscIdPagoAsc(idOrden);
        return cajaMapper.mapearAOrdenResponseDTO(orden, pagos);
    }

    // Genera el comprobante/recibo detallado para una orden liquidada (PAGADA) validando pertenencia para CLIENTE.
    @Transactional(readOnly = true)
    public ReciboPagoResponseDTO obtenerRecibo(Integer idOrden, Authentication auth) {
        OrdenCobro orden = buscarOrdenDetalleOError(idOrden);
        validarAccesoAOrden(orden, auth);

        if (orden.getEstado() != EstadoOrden.PAGADA) {
            throw new ConflictException(
                    "Solo se puede consultar el recibo de una orden en estado PAGADA; estado actual: "
                            + orden.getEstado());
        }

        List<Pago> pagos = pagoRepository.findByOrdenIdOrdenOrderByFechaPagoAscIdPagoAsc(idOrden);
        return cajaMapper.mapearAReciboResponseDTO(orden, pagos);
    }

    // Calcula el corte y resumen financiero de caja para una fecha especifica (por defecto hoy),
    // desglosando lo recaudado por metodo de pago junto con el conteo de pagos y ordenes liquidadas/pendientes.
    @Transactional(readOnly = true)
    public ResumenCajaDiariaResponseDTO obtenerResumenDiario(LocalDate fecha) {
        LocalDate fechaConsulta = (fecha != null) ? fecha : LocalDate.now();
        LocalDateTime inicioDia = fechaConsulta.atStartOfDay();
        LocalDateTime finDia = fechaConsulta.plusDays(1).atStartOfDay();

        List<Pago> pagosDelDia = pagoRepository
                .findByFechaPagoGreaterThanEqualAndFechaPagoLessThanOrderByFechaPagoAscIdPagoAsc(inicioDia, finDia);

        BigDecimal efectivo = sumarPorMetodo(pagosDelDia, MetodoPago.EFECTIVO);
        BigDecimal tarjeta = sumarPorMetodo(pagosDelDia, MetodoPago.TARJETA);
        BigDecimal transferencia = sumarPorMetodo(pagosDelDia, MetodoPago.TRANSFERENCIA);
        BigDecimal totalRecaudado = efectivo.add(tarjeta).add(transferencia).setScale(2, RoundingMode.HALF_UP);

        long ordenesLiquidadas = pagosDelDia.stream()
                .map(Pago::getOrden)
                .filter(orden -> orden.getEstado() == EstadoOrden.PAGADA)
                .map(OrdenCobro::getIdOrden)
                .distinct()
                .count();

        long ordenesPendientes = ordenCobroRepository.countByEstado(EstadoOrden.PENDIENTE_COBRO);

        return ResumenCajaDiariaResponseDTO.builder()
                .fecha(fechaConsulta)
                .efectivo(efectivo)
                .tarjeta(tarjeta)
                .transferencia(transferencia)
                .totalRecaudado(totalRecaudado)
                .cantidadPagos(pagosDelDia.size())
                .ordenesLiquidadas(ordenesLiquidadas)
                .ordenesPendientes(ordenesPendientes)
                .build();
    }

    // METODOS AUXILIARES PRIVADOS

    // Selecciona la consulta indexada mas acotada en PostgreSQL segun los filtros presentes.
    private List<OrdenCobro> consultarOrdenesBase(
            EstadoOrden estado,
            Integer idCliente,
            LocalDate desde,
            LocalDate hasta
    ) {
        if (desde != null && hasta != null) {
            return ordenCobroRepository
                    .findByFechaCreacionGreaterThanEqualAndFechaCreacionLessThanOrderByFechaCreacionDescIdOrdenDesc(
                            desde.atStartOfDay(),
                            hasta.plusDays(1).atStartOfDay()
                    );
        }
        if (idCliente != null) {
            return ordenCobroRepository.findByClienteIdClienteOrderByFechaCreacionDescIdOrdenDesc(idCliente);
        }
        if (estado != null) {
            return ordenCobroRepository.findByEstadoOrderByFechaCreacionDescIdOrdenDesc(estado);
        }
        return ordenCobroRepository.findAllByOrderByFechaCreacionDescIdOrdenDesc();
    }

    // Carga los pagos de un conjunto de ordenes en una sola consulta IN y mapea cada orden a su DTO sin N+1.
    private List<OrdenCobroResponseDTO> mapearListaOrdenesConPagos(List<OrdenCobro> ordenes) {
        if (ordenes.isEmpty()) {
            return List.of();
        }

        List<Integer> idsOrdenes = ordenes.stream()
                .map(OrdenCobro::getIdOrden)
                .toList();

        Map<Integer, List<Pago>> pagosPorOrden = pagoRepository
                .findByOrdenIdOrdenInOrderByFechaPagoAscIdPagoAsc(idsOrdenes)
                .stream()
                .collect(Collectors.groupingBy(pago -> pago.getOrden().getIdOrden()));

        return ordenes.stream()
                .map(orden -> cajaMapper.mapearAOrdenResponseDTO(
                        orden,
                        pagosPorOrden.getOrDefault(orden.getIdOrden(), List.of())
                ))
                .toList();
    }

    // Busca una orden por ID con su @EntityGraph completo o lanza 404 si no existe.
    private OrdenCobro buscarOrdenDetalleOError(Integer idOrden) {
        return ordenCobroRepository.findDetalleByIdOrden(idOrden)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontro la orden de cobro con ID: " + idOrden));
    }

    // Valida que si el usuario autenticado tiene rol CLIENTE, la orden pertenezca estrictamente a su perfil.
    private void validarAccesoAOrden(OrdenCobro orden, Authentication auth) {
        Usuario usuario = obtenerUsuarioAutenticado(auth);
        if (usuario.getRol() == Rol.CLIENTE) {
            Cliente cliente = obtenerPerfilClienteOError(usuario);
            if (!orden.getCliente().getIdCliente().equals(cliente.getIdCliente())) {
                throw new ForbiddenException(MENSAJE_SIN_PERMISO_ORDEN);
            }
        }
    }

    // Resuelve el usuario autenticado en base de datos a partir del correo almacenado en el token JWT.
    private Usuario obtenerUsuarioAutenticado(Authentication auth) {
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new ForbiddenException("No se pudo identificar al usuario autenticado");
        }
        return usuarioRepository.findByCorreo(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontro el usuario autenticado: " + auth.getName()));
    }

    // Resuelve el perfil de cliente vinculado a una cuenta de usuario con rol CLIENTE.
    private Cliente obtenerPerfilClienteOError(Usuario usuario) {
        return clienteRepository.findByIdUsuario(usuario.getIdUsuario())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Tu cuenta no tiene un perfil de cliente asociado"));
    }

    // Suma los montos de los pagos filtrados por un metodo de pago especifico a 2 decimales.
    private BigDecimal sumarPorMetodo(List<Pago> pagos, MetodoPago metodoPago) {
        return pagos.stream()
                .filter(p -> p.getMetodoPago() == metodoPago)
                .map(Pago::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
