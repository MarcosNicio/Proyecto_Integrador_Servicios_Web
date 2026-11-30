package com.veterinaria.caja.service;

import com.veterinaria.caja.dto.CobrarOrdenRequestDTO;
import com.veterinaria.caja.dto.OrdenCobroResponseDTO;
import com.veterinaria.caja.dto.PagoItemRequestDTO;
import com.veterinaria.caja.entity.EstadoOrden;
import com.veterinaria.caja.entity.OrdenCobro;
import com.veterinaria.caja.entity.OrdenDetalle;
import com.veterinaria.caja.entity.Pago;
import com.veterinaria.caja.entity.TipoItemOrden;
import com.veterinaria.caja.repository.OrdenCobroRepository;
import com.veterinaria.caja.repository.PagoRepository;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ConflictException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.inventario.dto.MovimientoInventarioRequestDTO;
import com.veterinaria.inventario.service.InventarioService;
import com.veterinaria.notificaciones.service.NotificacionService;
import com.veterinaria.personal.entity.Personal;
import com.veterinaria.personal.repository.PersonalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

// Servicio de logica de negocio especializado en las operaciones de cobro, pagos mixtos,
// descuento controlado de inventario (SALIDA_VENTA) y cancelacion de ordenes en caja.
@Service
@RequiredArgsConstructor
public class CajaCobroService {

    // Formato compacto de fecha utilizado para construir folios unicos de recibo (REC-YYYYMMDD-...)
    private static final DateTimeFormatter FORMATO_FECHA_FOLIO = DateTimeFormatter.BASIC_ISO_DATE;

    // Longitud maxima permitida para la columna PAGOS.referencia_pago
    private static final int MAX_LONGITUD_REFERENCIA = 100;

    // Repositorio JPA de ordenes de cobro con bloqueo pesimista para serializar pagos y cancelaciones
    private final OrdenCobroRepository ordenCobroRepository;

    // Repositorio JPA de pagos para consultar abonos previos y registrar nuevas transacciones
    private final PagoRepository pagoRepository;

    // Repositorio JPA de personal para asignar al cajero autenticado desde el JWT
    private final PersonalRepository personalRepository;

    // Servicio de inventario utilizado exclusivamente para descontar PRODUCTO_TIENDA con SALIDA_VENTA al liquidar
    private final InventarioService inventarioService;

    // Componente encargado de mapear entidades de caja y sumar pagos registrados
    private final CajaMapper cajaMapper;

    // Servicio de notificaciones para emitir RECIBO_PAGO cuando la orden se liquida al 100%
    private final NotificacionService notificacionService;

    // Registra uno o varios pagos (pago simple, abono parcial o pago mixto) sobre una orden PENDIENTE_COBRO.
    // Impide sobrepagos, genera un folio de recibo unico por cada partida y, al liquidarse el 100% del total,
    // cambia el estado a PAGADA y descuenta stock unicamente de los renglones PRODUCTO_TIENDA (nunca INSUMO_CLINICO).
    @Transactional
    public OrdenCobroResponseDTO cobrarOrden(Integer idOrden, CobrarOrdenRequestDTO dto, Authentication auth) {
        if (dto == null || dto.getPagos() == null || dto.getPagos().isEmpty()) {
            throw new BusinessException("Debe incluir al menos un pago para cobrar la orden");
        }

        OrdenCobro orden = buscarOrdenConBloqueoOError(idOrden);
        if (orden.getEstado() != EstadoOrden.PENDIENTE_COBRO) {
            throw new ConflictException(
                    "No se pueden registrar pagos sobre una orden en estado " + orden.getEstado());
        }

        List<Pago> pagosPrevios = pagoRepository.findByOrdenIdOrdenOrderByFechaPagoAscIdPagoAsc(idOrden);
        BigDecimal totalPagadoPrevio = cajaMapper.calcularTotalPagado(pagosPrevios);
        BigDecimal sumaPagosNuevos = calcularYValidarPagosNuevos(dto.getPagos());
        BigDecimal totalAcumulado = totalPagadoPrevio.add(sumaPagosNuevos).setScale(2, RoundingMode.HALF_UP);

        if (totalAcumulado.compareTo(orden.getTotal()) > 0) {
            BigDecimal saldoPendiente = orden.getTotal().subtract(totalPagadoPrevio).setScale(2, RoundingMode.HALF_UP);
            throw new BusinessException(
                    "El monto de los pagos excede el saldo pendiente de la orden. Saldo pendiente: "
                            + saldoPendiente + ", monto enviado: " + sumaPagosNuevos);
        }

        Personal cajero = resolverCajeroOpcional(auth);
        if (cajero != null) {
            orden.setCajero(cajero);
        }

        long secuenciaBase = pagoRepository.countByOrdenIdOrden(idOrden);
        String fechaCompacta = LocalDate.now().format(FORMATO_FECHA_FOLIO);
        List<Pago> nuevosPagos = new ArrayList<>();

        for (PagoItemRequestDTO itemPago : dto.getPagos()) {
            secuenciaBase++;
            String folioRecibo = generarFolioRecibo(fechaCompacta, orden.getIdOrden(), secuenciaBase);

            Pago pago = Pago.builder()
                    .orden(orden)
                    .metodoPago(itemPago.getMetodoPago())
                    .monto(itemPago.getMonto().setScale(2, RoundingMode.HALF_UP))
                    .referenciaPago(normalizarReferenciaPago(itemPago.getReferenciaPago()))
                    .folioRecibo(folioRecibo)
                    .reciboPdfUrl(null)
                    .build();
            nuevosPagos.add(pago);
        }

        pagoRepository.saveAllAndFlush(nuevosPagos);

        boolean ordenRecienLiquidada = totalAcumulado.compareTo(orden.getTotal()) == 0;
        if (ordenRecienLiquidada) {
            orden.setEstado(EstadoOrden.PAGADA);
            descontarInventarioProductosTienda(orden, auth);
        }

        OrdenCobro ordenActualizada = ordenCobroRepository.saveAndFlush(orden);
        List<Pago> todosLosPagos = pagoRepository.findByOrdenIdOrdenOrderByFechaPagoAscIdPagoAsc(idOrden);

        // Al completarse el 100% del pago, notifica automaticamente el recibo al cliente en IN_APP y EMAIL
        if (ordenRecienLiquidada) {
            notificacionService.notificarReciboPago(ordenActualizada, todosLosPagos);
        }

        return cajaMapper.mapearAOrdenResponseDTO(ordenActualizada, todosLosPagos);
    }

    // Cancela una orden en estado PENDIENTE_COBRO siempre que no tenga pagos registrados.
    // No revierte inventario porque PRODUCTO_TIENDA aun no se ha descontado y INSUMO_CLINICO ya se consumio en consulta.
    @Transactional
    public OrdenCobroResponseDTO cancelarOrden(Integer idOrden) {
        OrdenCobro orden = buscarOrdenConBloqueoOError(idOrden);

        if (orden.getEstado() != EstadoOrden.PENDIENTE_COBRO) {
            throw new ConflictException(
                    "Solo se pueden cancelar ordenes en estado PENDIENTE_COBRO; estado actual: " + orden.getEstado());
        }

        if (pagoRepository.existsByOrdenIdOrden(idOrden)) {
            throw new ConflictException(
                    "No se puede cancelar la orden #" + idOrden + " porque ya cuenta con pagos registrados");
        }

        orden.setEstado(EstadoOrden.CANCELADA);
        OrdenCobro ordenCancelada = ordenCobroRepository.saveAndFlush(orden);
        return cajaMapper.mapearAOrdenResponseDTO(ordenCancelada, List.of());
    }

    // METODOS AUXILIARES PRIVADOS

    // Obtiene una orden con bloqueo pesimista de escritura (SELECT ... FOR UPDATE) o lanza 404 si no existe.
    private OrdenCobro buscarOrdenConBloqueoOError(Integer idOrden) {
        return ordenCobroRepository.findWithLockByIdOrden(idOrden)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontro la orden de cobro con ID: " + idOrden));
    }

    // Valida cada partida de pago del request y retorna la suma total con escala de 2 decimales.
    private BigDecimal calcularYValidarPagosNuevos(List<PagoItemRequestDTO> pagosRequest) {
        BigDecimal suma = BigDecimal.ZERO;

        for (PagoItemRequestDTO item : pagosRequest) {
            if (item == null || item.getMetodoPago() == null) {
                throw new BusinessException("Cada pago debe especificar un metodo de pago valido");
            }
            if (item.getMonto() == null || item.getMonto().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("El monto de cada pago debe ser estrictamente mayor a 0");
            }
            suma = suma.add(item.getMonto().setScale(2, RoundingMode.HALF_UP));
        }

        return suma.setScale(2, RoundingMode.HALF_UP);
    }

    // Normaliza la referencia bancaria recortando espacios y validando su longitud maxima.
    private String normalizarReferenciaPago(String referencia) {
        if (referencia == null || referencia.isBlank()) {
            return null;
        }
        String limpia = referencia.trim();
        if (limpia.length() > MAX_LONGITUD_REFERENCIA) {
            throw new BusinessException(
                    "La referencia de pago no puede exceder los " + MAX_LONGITUD_REFERENCIA + " caracteres");
        }
        return limpia;
    }

    // Genera un folio unico y legible con formato REC-YYYYMMDD-<idOrden>-<nroSecuencia>.
    private String generarFolioRecibo(String fechaCompacta, Integer idOrden, long secuencia) {
        return "REC-" + fechaCompacta + "-" + idOrden + "-" + secuencia;
    }

    // Descuenta del inventario mediante SALIDA_VENTA unicamente los renglones de tipo PRODUCTO_TIENDA.
    // Los renglones INSUMO_CLINICO nunca se descuentan aqui porque ya generaron SALIDA_CONSULTA en expediente.
    private void descontarInventarioProductosTienda(OrdenCobro orden, Authentication auth) {
        List<OrdenDetalle> detallesTienda = orden.getDetalles().stream()
                .filter(d -> d.getTipoItem() == TipoItemOrden.PRODUCTO_TIENDA && d.getProducto() != null)
                .toList();

        if (detallesTienda.isEmpty()) {
            return;
        }

        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new BusinessException(
                    "Se requiere un usuario autenticado para registrar la salida de inventario por venta");
        }

        String correoUsuario = auth.getName();
        String referenciaVenta = "Orden #" + orden.getIdOrden();

        for (OrdenDetalle detalle : detallesTienda) {
            MovimientoInventarioRequestDTO movimientoDTO = MovimientoInventarioRequestDTO.builder()
                    .idProducto(detalle.getProducto().getIdProducto())
                    .cantidad(detalle.getCantidad())
                    .referencia(referenciaVenta)
                    .build();

            inventarioService.registrarSalidaVenta(movimientoDTO, correoUsuario);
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
