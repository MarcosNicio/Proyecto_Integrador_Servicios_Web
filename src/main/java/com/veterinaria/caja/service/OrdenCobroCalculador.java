package com.veterinaria.caja.service;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.caja.dto.CrearOrdenTiendaRequestDTO;
import com.veterinaria.caja.dto.ItemPreCuentaDTO;
import com.veterinaria.caja.entity.OrdenCobro;
import com.veterinaria.caja.entity.OrdenDetalle;
import com.veterinaria.caja.entity.TipoItemOrden;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ConflictException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.inventario.repository.InventarioProductoRepository;
import com.veterinaria.servicios.entity.Servicio;
import com.veterinaria.servicios.repository.ServicioRepository;
import com.veterinaria.servicios.service.ServicioService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;

// Componente responsable de construir renglones con snapshots historicos de precios,
// validar catalogos activos y stock acumulado de productos de tienda,
// y recalcular de forma centralizada subtotal, impuestos (app.caja.tasa-iva) y total de la orden.
@Component
@RequiredArgsConstructor
public class OrdenCobroCalculador {

    // Longitud maxima permitida por la columna ORDEN_DETALLES.descripcion_snapshot
    private static final int MAX_LONGITUD_DESCRIPCION_SNAPSHOT = 150;

    // Repositorio JPA del catalogo de servicios veterinarios
    private final ServicioRepository servicioRepository;

    // Servicio de catalogo de servicios usado para cotizar tarifas dinamicas por especie y peso
    private final ServicioService servicioService;

    // Repositorio JPA del catalogo de productos de inventario
    private final InventarioProductoRepository inventarioProductoRepository;

    // Tasa de impuesto aplicable sobre el subtotal de las ordenes (parametrizable via app.caja.tasa-iva)
    @Value("${app.caja.tasa-iva:0.16}")
    private BigDecimal tasaIva = new BigDecimal("0.16");

    // Construye un renglon valido para una pre-cuenta clinica (admite unicamente SERVICIO o INSUMO_CLINICO).
    public OrdenDetalle construirDetallePreCuenta(ItemPreCuentaDTO item, Cita cita) {
        if (item == null || item.getTipoItem() == null) {
            throw new BusinessException("Cada item de la pre-cuenta debe especificar un tipoItem valido");
        }
        if (item.getTipoItem() == TipoItemOrden.PRODUCTO_TIENDA) {
            throw new BusinessException(
                    "Una pre-cuenta clinica solo admite items de tipo SERVICIO o INSUMO_CLINICO");
        }
        validarCantidadPositiva(item.getCantidad());

        return switch (item.getTipoItem()) {
            case SERVICIO -> {
                validarReferenciasServicio(item.getIdServicio(), item.getIdProducto());
                Servicio servicio = buscarServicioActivoOError(item.getIdServicio());
                yield construirDetalleServicio(servicio, cita, item.getCantidad());
            }
            case INSUMO_CLINICO -> {
                validarReferenciasProducto(item.getIdServicio(), item.getIdProducto(), TipoItemOrden.INSUMO_CLINICO);
                InventarioProducto producto = buscarProductoActivoOError(item.getIdProducto());
                yield construirDetalleProducto(TipoItemOrden.INSUMO_CLINICO, producto, item.getCantidad());
            }
            case PRODUCTO_TIENDA -> throw new BusinessException(
                    "Una pre-cuenta clinica solo admite items de tipo SERVICIO o INSUMO_CLINICO");
        };
    }

    // Construye un renglon de producto de tienda para ventas directas en mostrador.
    public OrdenDetalle construirDetalleTienda(CrearOrdenTiendaRequestDTO.ItemTiendaDTO item) {
        if (item == null || item.getIdProducto() == null) {
            throw new BusinessException("Cada item de venta de tienda debe especificar un idProducto valido");
        }
        validarCantidadPositiva(item.getCantidad());
        InventarioProducto producto = buscarProductoActivoOError(item.getIdProducto());
        return construirDetalleProducto(TipoItemOrden.PRODUCTO_TIENDA, producto, item.getCantidad());
    }

    // Construye un renglon generico (SERVICIO, INSUMO_CLINICO o PRODUCTO_TIENDA) al agregar detalles en caja.
    public OrdenDetalle construirDetalleGenerico(
            TipoItemOrden tipoItem,
            Integer idServicio,
            Integer idProducto,
            Integer cantidad,
            Cita citaAsociada
    ) {
        if (tipoItem == null) {
            throw new BusinessException("El tipo de item es obligatorio para agregar un detalle");
        }
        validarCantidadPositiva(cantidad);

        return switch (tipoItem) {
            case SERVICIO -> {
                validarReferenciasServicio(idServicio, idProducto);
                Servicio servicio = buscarServicioActivoOError(idServicio);
                yield construirDetalleServicio(servicio, citaAsociada, cantidad);
            }
            case INSUMO_CLINICO, PRODUCTO_TIENDA -> {
                validarReferenciasProducto(idServicio, idProducto, tipoItem);
                InventarioProducto producto = buscarProductoActivoOError(idProducto);
                yield construirDetalleProducto(tipoItem, producto, cantidad);
            }
        };
    }

    // Verifica que el stock disponible cubra la cantidad acumulada de cada PRODUCTO_TIENDA incluido en la orden.
    // No descuenta existencias todavia para evitar reversiones en Kardex si se quita un detalle o se cancela la orden.
    public void validarStockAcumuladoProductosTienda(OrdenCobro orden) {
        Map<Integer, Integer> cantidadesPorProducto = new HashMap<>();
        Map<Integer, InventarioProducto> productosPorId = new HashMap<>();

        for (OrdenDetalle detalle : orden.getDetalles()) {
            if (detalle.getTipoItem() == TipoItemOrden.PRODUCTO_TIENDA && detalle.getProducto() != null) {
                Integer idProducto = detalle.getProducto().getIdProducto();
                cantidadesPorProducto.merge(idProducto, detalle.getCantidad(), Integer::sum);
                productosPorId.putIfAbsent(idProducto, detalle.getProducto());
            }
        }

        for (Map.Entry<Integer, Integer> entrada : cantidadesPorProducto.entrySet()) {
            InventarioProducto producto = productosPorId.get(entrada.getKey());
            int requerido = entrada.getValue();
            int disponible = producto.getStockActual() != null ? producto.getStockActual() : 0;

            if (disponible < requerido) {
                throw new ConflictException(
                        "Stock insuficiente para el producto de tienda '" + producto.getNombre()
                                + "'. Disponible: " + disponible + ", requerido: " + requerido);
            }
        }
    }

    // Recalcula de forma centralizada subtotal, impuestos y total de la cabecera usando BigDecimal y RoundingMode.HALF_UP.
    public void recalcularTotales(OrdenCobro orden) {
        BigDecimal subtotal = orden.getDetalles().stream()
                .map(OrdenDetalle::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal tasaAplicable = (tasaIva != null && tasaIva.compareTo(BigDecimal.ZERO) >= 0)
                ? tasaIva
                : BigDecimal.ZERO;

        BigDecimal impuestos = subtotal.multiply(tasaAplicable)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal total = subtotal.add(impuestos)
                .setScale(2, RoundingMode.HALF_UP);

        orden.setSubtotal(subtotal);
        orden.setImpuestos(impuestos);
        orden.setTotal(total);
    }

    // METODOS AUXILIARES PRIVADOS

    // Construye un detalle de tipo SERVICIO congelando descripcion y precio unitario (tarifa dinamica o precioBase).
    private OrdenDetalle construirDetalleServicio(Servicio servicio, Cita cita, Integer cantidad) {
        BigDecimal precioUnitario = resolverPrecioServicio(servicio, cita);
        BigDecimal precioCongelado = precioUnitario.setScale(2, RoundingMode.HALF_UP);
        BigDecimal subtotalDetalle = precioCongelado
                .multiply(BigDecimal.valueOf(cantidad))
                .setScale(2, RoundingMode.HALF_UP);

        return OrdenDetalle.builder()
                .tipoItem(TipoItemOrden.SERVICIO)
                .servicio(servicio)
                .producto(null)
                .descripcionSnapshot(recortarDescripcion(servicio.getNombre()))
                .cantidad(cantidad)
                .precioUnitarioSnapshot(precioCongelado)
                .subtotal(subtotalDetalle)
                .build();
    }

    // Construye un detalle de producto (INSUMO_CLINICO o PRODUCTO_TIENDA) congelando descripcion y precio unitario.
    private OrdenDetalle construirDetalleProducto(
            TipoItemOrden tipoItem,
            InventarioProducto producto,
            Integer cantidad
    ) {
        BigDecimal precioCongelado = producto.getPrecioUnitario().setScale(2, RoundingMode.HALF_UP);
        BigDecimal subtotalDetalle = precioCongelado
                .multiply(BigDecimal.valueOf(cantidad))
                .setScale(2, RoundingMode.HALF_UP);

        return OrdenDetalle.builder()
                .tipoItem(tipoItem)
                .servicio(null)
                .producto(producto)
                .descripcionSnapshot(recortarDescripcion(producto.getNombre()))
                .cantidad(cantidad)
                .precioUnitarioSnapshot(precioCongelado)
                .subtotal(subtotalDetalle)
                .build();
    }

    // Cotiza un servicio usando tarifa dinamica por especie y peso si la cita tiene mascota con peso mayor a 0;
    // en caso contrario toma servicio.precioBase como valor de respaldo.
    private BigDecimal resolverPrecioServicio(Servicio servicio, Cita cita) {
        if (cita != null && cita.getMascota() != null) {
            Mascota mascota = cita.getMascota();
            String especie = mascota.getEspecie();
            BigDecimal pesoKg = mascota.getPesoActualKg();

            if (especie != null && !especie.isBlank()
                    && pesoKg != null && pesoKg.compareTo(BigDecimal.ZERO) > 0) {
                return servicioService
                        .calcularPrecio(servicio.getIdServicio(), especie, pesoKg)
                        .getPrecioFinal();
            }
        }
        return servicio.getPrecioBase();
    }

    // Busca un servicio del catalogo y valida que se encuentre activo.
    private Servicio buscarServicioActivoOError(Integer idServicio) {
        Servicio servicio = servicioRepository.findById(idServicio)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontro el servicio con ID: " + idServicio));

        if (!Boolean.TRUE.equals(servicio.getActivo())) {
            throw new BusinessException(
                    "El servicio '" + servicio.getNombre() + "' se encuentra inactivo y no puede agregarse a la orden");
        }
        return servicio;
    }

    // Busca un producto del inventario y valida que se encuentre activo.
    private InventarioProducto buscarProductoActivoOError(Integer idProducto) {
        InventarioProducto producto = inventarioProductoRepository.findById(idProducto)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontro el producto de inventario con ID: " + idProducto));

        if (!Boolean.TRUE.equals(producto.getActivo())) {
            throw new BusinessException(
                    "El producto '" + producto.getNombre() + "' se encuentra inactivo y no puede agregarse a la orden");
        }
        return producto;
    }

    // Valida que la cantidad de un renglon sea un entero estrictamente positivo.
    private void validarCantidadPositiva(Integer cantidad) {
        if (cantidad == null || cantidad < 1) {
            throw new BusinessException("La cantidad del item debe ser mayor o igual a 1");
        }
    }

    // Valida que un item de tipo SERVICIO incluya idServicio y omita idProducto.
    private void validarReferenciasServicio(Integer idServicio, Integer idProducto) {
        if (idServicio == null) {
            throw new BusinessException("Para un item de tipo SERVICIO el campo idServicio es obligatorio");
        }
        if (idProducto != null) {
            throw new BusinessException("Un item de tipo SERVICIO no debe especificar idProducto");
        }
    }

    // Valida que un item de tipo producto incluya idProducto y omita idServicio.
    private void validarReferenciasProducto(Integer idServicio, Integer idProducto, TipoItemOrden tipoItem) {
        if (idProducto == null) {
            throw new BusinessException("Para un item de tipo " + tipoItem + " el campo idProducto es obligatorio");
        }
        if (idServicio != null) {
            throw new BusinessException("Un item de tipo " + tipoItem + " no debe especificar idServicio");
        }
    }

    // Recorta y normaliza la descripcion para cumplir el limite de 150 caracteres de ORDEN_DETALLES.descripcion_snapshot.
    private String recortarDescripcion(String descripcion) {
        if (descripcion == null) {
            return "";
        }
        String limpia = descripcion.trim();
        if (limpia.length() <= MAX_LONGITUD_DESCRIPCION_SNAPSHOT) {
            return limpia;
        }
        return limpia.substring(0, MAX_LONGITUD_DESCRIPCION_SNAPSHOT);
    }
}
