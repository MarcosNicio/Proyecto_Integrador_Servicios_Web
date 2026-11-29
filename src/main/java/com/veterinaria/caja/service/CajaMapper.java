package com.veterinaria.caja.service;

import com.veterinaria.caja.dto.OrdenCobroResponseDTO;
import com.veterinaria.caja.dto.OrdenDetalleResponseDTO;
import com.veterinaria.caja.dto.PagoResponseDTO;
import com.veterinaria.caja.dto.ReciboPagoResponseDTO;
import com.veterinaria.caja.entity.EstadoOrden;
import com.veterinaria.caja.entity.OrdenCobro;
import com.veterinaria.caja.entity.OrdenDetalle;
import com.veterinaria.caja.entity.Pago;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.personal.entity.Personal;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

// Componente dedicado exclusivamente al mapeo entre las entidades del modulo caja
// (OrdenCobro, OrdenDetalle y Pago) y sus DTOs de respuesta y comprobante de pago.
@Component
public class CajaMapper {

    // Constante monetaria en cero con escala de 2 decimales
    private static final BigDecimal CERO_MONETARIO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    // Convierte una entidad OrdenCobro y sus pagos al DTO principal de respuesta,
    // calculando totalPagado y saldoPendiente segun el estado actual de la orden.
    public OrdenCobroResponseDTO mapearAOrdenResponseDTO(OrdenCobro orden, List<Pago> pagos) {
        List<Pago> listaPagos = (pagos != null) ? pagos : List.of();
        BigDecimal totalPagado = calcularTotalPagado(listaPagos);

        BigDecimal saldoPendiente = (orden.getEstado() == EstadoOrden.CANCELADA)
                ? CERO_MONETARIO
                : orden.getTotal().subtract(totalPagado).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        List<OrdenDetalleResponseDTO> detallesDTO = mapearDetallesOrdenados(orden.getDetalles());
        List<PagoResponseDTO> pagosDTO = listaPagos.stream()
                .map(this::mapearAPagoResponseDTO)
                .toList();

        Cliente cliente = orden.getCliente();
        Personal veterinario = orden.getVeterinario();
        Personal cajero = orden.getCajero();

        return OrdenCobroResponseDTO.builder()
                .idOrden(orden.getIdOrden())
                .estado(orden.getEstado())
                .fechaCreacion(orden.getFechaCreacion())
                .idCita(orden.getCita() != null ? orden.getCita().getIdCita() : null)
                .idCliente(cliente.getIdCliente())
                .nombreCliente(formatearNombreCompleto(cliente.getNombre(), cliente.getApellidos()))
                .telefonoCliente(cliente.getTelefono())
                .idVeterinario(veterinario != null ? veterinario.getIdPersonal() : null)
                .nombreVeterinario(veterinario != null
                        ? formatearNombreCompleto(veterinario.getNombre(), veterinario.getApellidos())
                        : null)
                .idCajero(cajero != null ? cajero.getIdPersonal() : null)
                .nombreCajero(cajero != null
                        ? formatearNombreCompleto(cajero.getNombre(), cajero.getApellidos())
                        : null)
                .subtotal(orden.getSubtotal())
                .impuestos(orden.getImpuestos())
                .total(orden.getTotal())
                .totalPagado(totalPagado)
                .saldoPendiente(saldoPendiente)
                .detalles(detallesDTO)
                .pagos(pagosDTO)
                .build();
    }

    // Convierte una orden liquidada (PAGADA) y sus pagos al DTO orientado a comprobante/recibo de pago.
    public ReciboPagoResponseDTO mapearAReciboResponseDTO(OrdenCobro orden, List<Pago> pagos) {
        List<Pago> listaPagos = (pagos != null) ? pagos : List.of();
        BigDecimal totalPagado = calcularTotalPagado(listaPagos);

        LocalDateTime fechaLiquidacion = listaPagos.stream()
                .map(Pago::getFechaPago)
                .filter(fecha -> fecha != null)
                .max(LocalDateTime::compareTo)
                .orElse(orden.getFechaCreacion());

        Cliente cliente = orden.getCliente();
        Personal veterinario = orden.getVeterinario();
        Personal cajero = orden.getCajero();

        return ReciboPagoResponseDTO.builder()
                .idOrden(orden.getIdOrden())
                .idCita(orden.getCita() != null ? orden.getCita().getIdCita() : null)
                .estado(orden.getEstado())
                .fechaEmisionOrden(orden.getFechaCreacion())
                .fechaLiquidacion(fechaLiquidacion)
                .idCliente(cliente.getIdCliente())
                .nombreCliente(formatearNombreCompleto(cliente.getNombre(), cliente.getApellidos()))
                .telefonoCliente(cliente.getTelefono())
                .direccionCliente(cliente.getDireccion())
                .nombreVeterinario(veterinario != null
                        ? formatearNombreCompleto(veterinario.getNombre(), veterinario.getApellidos())
                        : null)
                .nombreCajero(cajero != null
                        ? formatearNombreCompleto(cajero.getNombre(), cajero.getApellidos())
                        : null)
                .subtotal(orden.getSubtotal())
                .impuestos(orden.getImpuestos())
                .total(orden.getTotal())
                .totalPagado(totalPagado)
                .detalles(mapearDetallesOrdenados(orden.getDetalles()))
                .pagos(listaPagos.stream().map(this::mapearAPagoResponseDTO).toList())
                .build();
    }

    // Mapea una entidad OrdenDetalle a su DTO preservando la descripcion y precio unitario congelados.
    public OrdenDetalleResponseDTO mapearADetalleResponseDTO(OrdenDetalle detalle) {
        return OrdenDetalleResponseDTO.builder()
                .idDetalle(detalle.getIdDetalle())
                .tipoItem(detalle.getTipoItem())
                .idServicio(detalle.getServicio() != null ? detalle.getServicio().getIdServicio() : null)
                .idProducto(detalle.getProducto() != null ? detalle.getProducto().getIdProducto() : null)
                .descripcionSnapshot(detalle.getDescripcionSnapshot())
                .cantidad(detalle.getCantidad())
                .precioUnitarioSnapshot(detalle.getPrecioUnitarioSnapshot())
                .subtotal(detalle.getSubtotal())
                .build();
    }

    // Mapea una entidad Pago a su DTO de respuesta.
    public PagoResponseDTO mapearAPagoResponseDTO(Pago pago) {
        return PagoResponseDTO.builder()
                .idPago(pago.getIdPago())
                .idOrden(pago.getOrden().getIdOrden())
                .metodoPago(pago.getMetodoPago())
                .monto(pago.getMonto())
                .referenciaPago(pago.getReferenciaPago())
                .folioRecibo(pago.getFolioRecibo())
                .reciboPdfUrl(pago.getReciboPdfUrl())
                .fechaPago(pago.getFechaPago())
                .build();
    }

    // Suma los montos de una lista de pagos con escala monetaria de 2 decimales (HALF_UP).
    public BigDecimal calcularTotalPagado(List<Pago> pagos) {
        if (pagos == null || pagos.isEmpty()) {
            return CERO_MONETARIO;
        }
        return pagos.stream()
                .map(Pago::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    // Ordena los renglones por idDetalle ascendente para entregar una lista deterministica en JSON.
    private List<OrdenDetalleResponseDTO> mapearDetallesOrdenados(List<OrdenDetalle> detalles) {
        if (detalles == null || detalles.isEmpty()) {
            return List.of();
        }
        return detalles.stream()
                .sorted(Comparator.comparing(
                        OrdenDetalle::getIdDetalle,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .map(this::mapearADetalleResponseDTO)
                .toList();
    }

    // Combina nombre y apellidos eliminando espacios sobrantes.
    private String formatearNombreCompleto(String nombre, String apellidos) {
        String n = nombre != null ? nombre.trim() : "";
        String a = apellidos != null ? apellidos.trim() : "";
        return (n + " " + a).trim();
    }
}
