package com.veterinaria.expediente.service;

import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.repository.MascotaRepository;
import com.veterinaria.clientes.service.ValidadorAccesoCliente;
import com.veterinaria.common.exception.BusinessException;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.expediente.dto.CarnetRequestDTO;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO.AplicacionResponse;
import com.veterinaria.expediente.entity.CarnetVacunacion;
import com.veterinaria.expediente.entity.ConsultaSoap;
import com.veterinaria.expediente.repository.CarnetVacunacionRepository;
import com.veterinaria.expediente.repository.ConsultaSoapRepository;
import com.veterinaria.inventario.entity.InventarioProducto;
import com.veterinaria.inventario.repository.InventarioProductoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Carnet de vacunación: registrar una aplicación suelta y consultar el carnet de una mascota.
 */
@Service
@RequiredArgsConstructor
public class CarnetService {

    private final CarnetVacunacionRepository carnetRepository;
    private final MascotaRepository mascotaRepository;
    private final ConsultaSoapRepository consultaRepository;
    private final InventarioProductoRepository productoRepository;
    private final ValidadorAccesoCliente validadorAccesoCliente;
    private final ExpedienteMapper mapper;

    /**
     * Registra una vacuna o desparasitación. No descuenta inventario: si el producto salió del almacén,
     * se registra su salida aparte (o se incluye como insumo al guardar la consulta).
     */
    @Transactional
    public AplicacionResponse registrar(CarnetRequestDTO dto) {
        Mascota mascota = mascotaRepository.findById(dto.getIdMascota())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la mascota con ID: " + dto.getIdMascota()));
        if (!Boolean.TRUE.equals(mascota.getActivo())) {
            throw new BusinessException("La mascota está dada de baja");
        }

        LocalDate aplicacion = dto.getFechaAplicacion() != null ? dto.getFechaAplicacion() : LocalDate.now();
        if (aplicacion.isAfter(LocalDate.now())) {
            throw new BusinessException("La fecha de aplicación no puede ser futura");
        }
        if (dto.getFechaProximaDosis() != null && !dto.getFechaProximaDosis().isAfter(aplicacion)) {
            throw new BusinessException("La fecha de la próxima dosis debe ser posterior a la de la aplicación");
        }

        ConsultaSoap consulta = null;
        if (dto.getIdConsulta() != null) {
            consulta = consultaRepository.findById(dto.getIdConsulta())
                    .orElseThrow(() -> new ResourceNotFoundException("No se encontró la consulta con ID: " + dto.getIdConsulta()));
            if (!consulta.getMascota().getIdMascota().equals(mascota.getIdMascota())) {
                throw new BusinessException("La consulta indicada no pertenece a esa mascota");
            }
        }
        InventarioProducto producto = dto.getIdProducto() == null ? null
                : productoRepository.findById(dto.getIdProducto()).orElseThrow(() -> new ResourceNotFoundException(
                "No se encontró el producto de inventario con ID: " + dto.getIdProducto()));

        CarnetVacunacion guardado = carnetRepository.saveAndFlush(CarnetVacunacion.builder()
                .mascota(mascota)
                .consulta(consulta)
                .producto(producto)
                .tipo(dto.getTipo())
                .nombreBiologico(dto.getNombreBiologico().trim())
                .lote(dto.getLote() == null || dto.getLote().isBlank() ? null : dto.getLote().trim())
                .fechaAplicacion(aplicacion)
                .fechaProximaDosis(dto.getFechaProximaDosis())
                .build());
        return mapper.aAplicacionResponse(guardado);
    }

    /** Carnet de la mascota, de la aplicación más reciente a la más antigua. Un CLIENTE solo ve el de las suyas. */
    @Transactional(readOnly = true)
    public List<AplicacionResponse> listarPorMascota(Integer idMascota) {
        Mascota mascota = mascotaRepository.findById(idMascota)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la mascota con ID: " + idMascota));
        validadorAccesoCliente.validarAccesoAMascota(mascota);
        return carnetRepository.findByMascotaIdMascotaOrderByFechaAplicacionDescIdCarnetDesc(idMascota).stream()
                .map(mapper::aAplicacionResponse).toList();
    }
}
