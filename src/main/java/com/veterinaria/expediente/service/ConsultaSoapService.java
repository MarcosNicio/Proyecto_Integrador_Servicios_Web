package com.veterinaria.expediente.service;

import com.veterinaria.agenda.entity.Cita;
import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.agenda.repository.CitaRepository;
import com.veterinaria.auth.entity.Rol;
import com.veterinaria.auth.entity.Usuario;
import com.veterinaria.auth.repository.UsuarioRepository;
import com.veterinaria.caja.dto.CrearPreCuentaConsultaDTO;
import com.veterinaria.caja.dto.ItemPreCuentaDTO;
import com.veterinaria.caja.dto.OrdenCobroResponseDTO;
import com.veterinaria.caja.entity.TipoItemOrden;
import com.veterinaria.caja.service.CajaService;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ConflictException;
import com.veterinaria.common.exception.ForbiddenException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.expediente.dto.ConsultaSoapRequestDTO;
import com.veterinaria.expediente.dto.ConsultaSoapRequestDTO.AplicacionRequest;
import com.veterinaria.expediente.dto.ConsultaSoapRequestDTO.InsumoRequest;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO;
import com.veterinaria.expediente.entity.CarnetVacunacion;
import com.veterinaria.expediente.entity.ConsultaSoap;
import com.veterinaria.expediente.entity.RecetaMedica;
import com.veterinaria.expediente.repository.CarnetVacunacionRepository;
import com.veterinaria.expediente.repository.ConsultaSoapRepository;
import com.veterinaria.expediente.repository.RecetaMedicaRepository;
import com.veterinaria.inventario.dto.MovimientoInventarioRequestDTO;
import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.inventario.entity.TipoProducto;
import com.veterinaria.inventario.repository.InventarioProductoRepository;
import com.veterinaria.inventario.service.InventarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Guarda la consulta SOAP de una cita y dispara todo lo que depende de ella, <b>en una sola transacción</b>:
 * la consulta, el peso de la mascota, la receta, el carnet, el descuento de inventario, el cierre de la cita
 * y la orden de cobro. Si cualquier paso falla (por ejemplo, stock insuficiente), no se guarda nada.
 */
@Service
@RequiredArgsConstructor
public class ConsultaSoapService {

    private final CitaRepository citaRepository;
    private final ConsultaSoapRepository consultaRepository;
    private final RecetaMedicaRepository recetaRepository;
    private final CarnetVacunacionRepository carnetRepository;
    private final MascotaRepository mascotaRepository;
    private final UsuarioRepository usuarioRepository;
    private final InventarioProductoRepository productoRepository;
    private final InventarioService inventarioService;
    private final CajaService cajaService;
    private final ExpedienteMapper mapper;

    /**
     * Guarda la consulta. Solo el veterinario de la cita (o el administrador) puede hacerlo, y la cita
     * debe estar {@code EN_ATENCION}.
     */
    @Transactional
    public ConsultaSoapResponseDTO guardar(ConsultaSoapRequestDTO dto, Authentication authentication) {
        Usuario usuario = obtenerUsuario(authentication);
        Cita cita = citaRepository.findWithLockByIdCita(dto.getIdCita())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la cita con ID: " + dto.getIdCita()));

        validarQuienAtiende(usuario, cita);
        if (cita.getEstado() != EstadoCita.EN_ATENCION) {
            throw new ConflictException("La consulta solo se guarda para una cita en atención; esta está en estado "
                    + cita.getEstado());
        }
        if (consultaRepository.existsByCitaIdCita(cita.getIdCita())) {
            throw new ConflictException("La cita ya tiene su consulta guardada");
        }

        List<InventarioProducto> productosInsumos = validarInsumos(dto.getInsumos());
        List<InventarioProducto> productosCarnet = validarAplicaciones(dto.getAplicaciones());

        Mascota mascota = cita.getMascota();
        ConsultaSoap consulta = consultaRepository.saveAndFlush(ConsultaSoap.builder()
                .cita(cita)
                .mascota(mascota)
                .veterinario(cita.getVeterinario())
                .motivoConsulta(dto.getMotivoConsulta().trim())
                .pesoKg(dto.getPesoKg())
                .temperaturaC(dto.getTemperaturaC())
                .frecuenciaCardiaca(dto.getFrecuenciaCardiaca())
                .frecuenciaRespiratoria(dto.getFrecuenciaRespiratoria())
                .diagnostico(dto.getDiagnostico().trim())
                .observacionesPlan(limpiar(dto.getObservacionesPlan()))
                .build());

        // El peso medido hoy pasa a ser el peso actual de la mascota (y entra en la cotización de servicios)
        if (dto.getPesoKg() != null) {
            mascota.setPesoActualKg(dto.getPesoKg());
            mascotaRepository.save(mascota);
        }

        RecetaMedica receta = null;
        if (dto.getReceta() != null) {
            receta = recetaRepository.save(RecetaMedica.builder()
                    .consulta(consulta)
                    .medicamentosDosis(dto.getReceta().getMedicamentosDosis().trim())
                    .indicaciones(limpiar(dto.getReceta().getIndicaciones()))
                    .build());
        }

        List<CarnetVacunacion> carnet = new ArrayList<>();
        if (dto.getAplicaciones() != null) {
            for (int i = 0; i < dto.getAplicaciones().size(); i++) {
                AplicacionRequest a = dto.getAplicaciones().get(i);
                carnet.add(carnetRepository.save(CarnetVacunacion.builder()
                        .mascota(mascota)
                        .consulta(consulta)
                        .producto(productosCarnet.get(i))
                        .tipo(a.getTipo())
                        .nombreBiologico(a.getNombreBiologico().trim())
                        .lote(limpiar(a.getLote()))
                        .fechaAplicacion(LocalDate.now())
                        .fechaProximaDosis(a.getFechaProximaDosis())
                        .build()));
            }
        }

        // Los insumos salen del inventario aquí; caja solo los cobra y nunca vuelve a descontarlos
        List<ItemPreCuentaDTO> items = new ArrayList<>();
        items.add(ItemPreCuentaDTO.builder().tipoItem(TipoItemOrden.SERVICIO)
                .idServicio(cita.getServicio().getIdServicio()).cantidad(1).build());
        if (dto.getInsumos() != null) {
            for (InsumoRequest insumo : dto.getInsumos()) {
                inventarioService.registrarSalidaConsulta(new MovimientoInventarioRequestDTO(
                        insumo.getIdProducto(), insumo.getCantidad(), "Consulta #" + consulta.getIdConsulta()),
                        usuario.getCorreo());
                items.add(ItemPreCuentaDTO.builder().tipoItem(TipoItemOrden.INSUMO_CLINICO)
                        .idProducto(insumo.getIdProducto()).cantidad(insumo.getCantidad()).build());
            }
        }

        cita.setEstado(EstadoCita.COMPLETADA);
        citaRepository.saveAndFlush(cita);

        OrdenCobroResponseDTO orden = cajaService.crearPreCuentaDesdeConsulta(
                CrearPreCuentaConsultaDTO.builder().idCita(cita.getIdCita()).items(items).build());

        return mapper.aConsultaResponse(consulta, cita.getEstado(), receta, dto.getInsumos(), productosInsumos, carnet, orden);
    }

    /** Solo el veterinario de la cita o un administrador pueden guardar su consulta. */
    private void validarQuienAtiende(Usuario usuario, Cita cita) {
        if (usuario.getRol() == Rol.ADMIN) {
            return;
        }
        Integer idUsuarioVeterinario = cita.getVeterinario().getUsuario().getIdUsuario();
        if (usuario.getRol() != Rol.VETERINARIO || !idUsuarioVeterinario.equals(usuario.getIdUsuario())) {
            throw new ForbiddenException("Solo el veterinario de la cita puede guardar su consulta");
        }
    }

    /** Los insumos deben existir, estar activos, no ser de tienda y no repetirse. */
    private List<InventarioProducto> validarInsumos(List<InsumoRequest> insumos) {
        List<InventarioProducto> productos = new ArrayList<>();
        if (insumos == null) {
            return productos;
        }
        Set<Integer> vistos = new HashSet<>();
        for (InsumoRequest insumo : insumos) {
            if (!vistos.add(insumo.getIdProducto())) {
                throw new BusinessException("El producto " + insumo.getIdProducto() + " está repetido en los insumos; suma sus cantidades");
            }
            InventarioProducto producto = productoRepository.findById(insumo.getIdProducto())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "No se encontró el producto de inventario con ID: " + insumo.getIdProducto()));
            if (!Boolean.TRUE.equals(producto.getActivo())) {
                throw new BusinessException("El producto '" + producto.getNombre() + "' está inactivo");
            }
            if (producto.getTipo() == TipoProducto.TIENDA) {
                throw new BusinessException("El producto '" + producto.getNombre()
                        + "' es de tienda y no puede aplicarse como insumo de la consulta");
            }
            productos.add(producto);
        }
        return productos;
    }

    /** Las aplicaciones deben tener una próxima dosis futura y, si traen producto, que exista. */
    private List<InventarioProducto> validarAplicaciones(List<AplicacionRequest> aplicaciones) {
        List<InventarioProducto> productos = new ArrayList<>();
        if (aplicaciones == null) {
            return productos;
        }
        for (AplicacionRequest a : aplicaciones) {
            if (a.getFechaProximaDosis() != null && !a.getFechaProximaDosis().isAfter(LocalDate.now())) {
                throw new BusinessException("La fecha de la próxima dosis debe ser posterior a hoy");
            }
            productos.add(a.getIdProducto() == null ? null : productoRepository.findById(a.getIdProducto())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "No se encontró el producto de inventario con ID: " + a.getIdProducto())));
        }
        return productos;
    }

    private Usuario obtenerUsuario(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new ForbiddenException("No se pudo identificar al usuario autenticado");
        }
        return usuarioRepository.findByCorreo(authentication.getName())
                .orElseThrow(() -> new ForbiddenException("No se pudo identificar al usuario autenticado"));
    }

    private String limpiar(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
