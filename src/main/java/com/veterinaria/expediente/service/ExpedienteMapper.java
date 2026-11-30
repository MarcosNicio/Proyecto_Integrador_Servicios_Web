package com.veterinaria.expediente.service;

import com.veterinaria.agenda.entity.EstadoCita;
import com.veterinaria.caja.dto.OrdenCobroResponseDTO;
import com.veterinaria.expediente.dto.ConsultaSoapRequestDTO.InsumoRequest;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO.AplicacionResponse;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO.InsumoResponse;
import com.veterinaria.expediente.dto.ConsultaSoapResponseDTO.RecetaResponse;
import com.veterinaria.expediente.entity.CarnetVacunacion;
import com.veterinaria.expediente.entity.ConsultaSoap;
import com.veterinaria.expediente.entity.RecetaMedica;
import com.veterinaria.inventario.entity.InventarioProducto;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Convierte las entidades del expediente en los DTOs de respuesta.
 */
@Component
public class ExpedienteMapper {

    /** Respuesta de una consulta recién guardada. */
    public ConsultaSoapResponseDTO aConsultaResponse(ConsultaSoap consulta, EstadoCita estadoCita, RecetaMedica receta,
                                                     List<InsumoRequest> insumos, List<InventarioProducto> productos,
                                                     List<CarnetVacunacion> carnet, OrdenCobroResponseDTO orden) {
        List<InsumoResponse> insumosResponse = new ArrayList<>();
        if (insumos != null) {
            for (int i = 0; i < insumos.size(); i++) {
                insumosResponse.add(InsumoResponse.builder().idProducto(insumos.get(i).getIdProducto())
                        .nombre(productos.get(i).getNombre()).cantidad(insumos.get(i).getCantidad()).build());
            }
        }
        return ConsultaSoapResponseDTO.builder()
                .idConsulta(consulta.getIdConsulta())
                .idCita(consulta.getCita().getIdCita())
                .estadoCita(estadoCita)
                .idMascota(consulta.getMascota().getIdMascota())
                .nombreMascota(consulta.getMascota().getNombre())
                .idVeterinario(consulta.getVeterinario().getIdPersonal())
                .nombreVeterinario((consulta.getVeterinario().getNombre() + " " + consulta.getVeterinario().getApellidos()).trim())
                .fechaConsulta(consulta.getFechaConsulta())
                .motivoConsulta(consulta.getMotivoConsulta())
                .pesoKg(consulta.getPesoKg())
                .temperaturaC(consulta.getTemperaturaC())
                .frecuenciaCardiaca(consulta.getFrecuenciaCardiaca())
                .frecuenciaRespiratoria(consulta.getFrecuenciaRespiratoria())
                .diagnostico(consulta.getDiagnostico())
                .observacionesPlan(consulta.getObservacionesPlan())
                .receta(receta == null ? null : aRecetaResponse(receta))
                .insumos(insumosResponse)
                .aplicaciones(carnet.stream().map(this::aAplicacionResponse).toList())
                .idOrdenCobro(orden.getIdOrden())
                .totalOrdenCobro(orden.getTotal())
                .build();
    }

    public RecetaResponse aRecetaResponse(RecetaMedica receta) {
        return RecetaResponse.builder().idReceta(receta.getIdReceta())
                .medicamentosDosis(receta.getMedicamentosDosis()).indicaciones(receta.getIndicaciones())
                .archivoPdfUrl(receta.getArchivoPdfUrl()).fechaEmision(receta.getFechaEmision()).build();
    }

    public AplicacionResponse aAplicacionResponse(CarnetVacunacion c) {
        return AplicacionResponse.builder().idCarnet(c.getIdCarnet())
                .idConsulta(c.getConsulta() == null ? null : c.getConsulta().getIdConsulta()).tipo(c.getTipo())
                .nombreBiologico(c.getNombreBiologico()).lote(c.getLote())
                .idProducto(c.getProducto() == null ? null : c.getProducto().getIdProducto())
                .fechaAplicacion(c.getFechaAplicacion()).fechaProximaDosis(c.getFechaProximaDosis()).build();
    }
}
