package com.veterinaria.documentos.service;

import com.veterinaria.caja.dto.OrdenDetalleResponseDTO;
import com.veterinaria.caja.dto.PagoResponseDTO;
import com.veterinaria.caja.dto.ReciboPagoResponseDTO;
import com.veterinaria.caja.entity.Pago;
import com.veterinaria.caja.repository.PagoRepository;
import com.veterinaria.caja.service.CajaConsultaService;
import com.veterinaria.clientes.entity.Cliente;
import com.veterinaria.clientes.entity.Mascota;
import com.veterinaria.clientes.service.ValidadorAccesoCliente;
import com.veterinaria.common.exception.ResourceNotFoundException;
import com.veterinaria.common.util.PdfGenerador;
import com.veterinaria.common.util.PdfGenerador.DatosClinica;
import com.veterinaria.common.util.PdfGenerador.RecetaPdf;
import com.veterinaria.common.util.PdfGenerador.RenglonTicket;
import com.veterinaria.common.util.PdfGenerador.TicketPdf;
import com.veterinaria.expediente.entity.ConsultaSoap;
import com.veterinaria.expediente.entity.RecetaMedica;
import com.veterinaria.expediente.repository.RecetaMedicaRepository;
import com.veterinaria.personal.entity.Personal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Arma los datos de la receta médica y del recibo de pago desde la base y los entrega al generador de PDFs.
 * Al generar un documento por primera vez guarda su dirección ({@code archivo_pdf_url} de la receta y
 * {@code recibo_pdf_url} del pago).
 */
@Service
public class DocumentoPdfService {

    private final RecetaMedicaRepository recetaRepository;
    private final PagoRepository pagoRepository;
    private final CajaConsultaService cajaConsultaService;
    private final ValidadorAccesoCliente validadorAccesoCliente;
    private final PdfGenerador generador;
    private final DatosClinica clinica;

    public DocumentoPdfService(RecetaMedicaRepository recetaRepository,
                               PagoRepository pagoRepository,
                               CajaConsultaService cajaConsultaService,
                               ValidadorAccesoCliente validadorAccesoCliente,
                               PdfGenerador generador,
                               @Value("${app.clinica.nombre}") String nombre,
                               @Value("${app.clinica.direccion}") String direccion,
                               @Value("${app.clinica.telefono}") String telefono,
                               @Value("${app.clinica.rfc}") String rfc) {
        this.recetaRepository = recetaRepository;
        this.pagoRepository = pagoRepository;
        this.cajaConsultaService = cajaConsultaService;
        this.validadorAccesoCliente = validadorAccesoCliente;
        this.generador = generador;
        this.clinica = new DatosClinica(nombre, direccion, telefono, rfc);
    }

    /** Un documento listo para descargar. */
    public record Documento(byte[] contenido, String nombreArchivo) {
    }

    /**
     * PDF de una receta. Un CLIENTE solo descarga las de sus mascotas (403 si no).
     */
    @Transactional
    public Documento receta(Integer idReceta) {
        RecetaMedica receta = recetaRepository.findById(idReceta)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la receta con ID: " + idReceta));
        ConsultaSoap consulta = receta.getConsulta();
        Mascota mascota = consulta.getMascota();
        validadorAccesoCliente.validarAccesoAMascota(mascota);

        Cliente cliente = mascota.getCliente();
        Personal veterinario = consulta.getVeterinario();
        String folio = String.format("REC-%06d", receta.getIdReceta());
        byte[] pdf = generador.generarReceta(new RecetaPdf(clinica, folio, receta.getFechaEmision(),
                mascota.getNombre(), mascota.getEspecie(), mascota.getRaza(), mascota.getPesoActualKg(),
                nombreCompleto(cliente.getNombre(), cliente.getApellidos()),
                nombreCompleto(veterinario.getNombre(), veterinario.getApellidos()), veterinario.getCedulaProfesional(),
                consulta.getMotivoConsulta(), consulta.getDiagnostico(), receta.getMedicamentosDosis(),
                receta.getIndicaciones(), consulta.getObservacionesPlan()));

        if (receta.getArchivoPdfUrl() == null) {
            receta.setArchivoPdfUrl("/api/recetas/" + receta.getIdReceta() + "/pdf");
            recetaRepository.save(receta);
        }
        return new Documento(pdf, "receta-" + folio + ".pdf");
    }

    /**
     * PDF del recibo de un pago. La orden debe estar liquidada (PAGADA) y un CLIENTE solo descarga los de
     * sus órdenes; ambas reglas las valida caja al armar el recibo.
     */
    @Transactional
    public Documento ticketPago(Integer idPago, Authentication authentication) {
        Pago pago = pagoRepository.findById(idPago)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el pago con ID: " + idPago));
        ReciboPagoResponseDTO recibo = cajaConsultaService.obtenerRecibo(pago.getOrden().getIdOrden(), authentication);

        List<RenglonTicket> renglones = recibo.getDetalles().stream().map(this::aRenglon).toList();
        PagoResponseDTO delPago = recibo.getPagos().stream()
                .filter(p -> p.getIdPago().equals(idPago)).findFirst().orElseThrow();
        byte[] pdf = generador.generarTicket(new TicketPdf(clinica, pago.getFolioRecibo(), pago.getFechaPago(),
                recibo.getNombreCliente(), recibo.getTelefonoCliente(), recibo.getDireccionCliente(),
                recibo.getNombreCajero(), renglones, recibo.getSubtotal(), recibo.getImpuestos(), recibo.getTotal(),
                delPago.getMetodoPago().name(), delPago.getMonto(), delPago.getReferenciaPago(), recibo.getTotalPagado()));

        if (pago.getReciboPdfUrl() == null) {
            pago.setReciboPdfUrl("/api/pagos/" + pago.getIdPago() + "/pdf");
            pagoRepository.save(pago);
        }
        return new Documento(pdf, "recibo-" + pago.getFolioRecibo() + ".pdf");
    }

    private RenglonTicket aRenglon(OrdenDetalleResponseDTO d) {
        return new RenglonTicket(d.getDescripcionSnapshot(), d.getCantidad(), d.getPrecioUnitarioSnapshot(), d.getSubtotal());
    }

    private String nombreCompleto(String nombre, String apellidos) {
        return ((nombre == null ? "" : nombre) + " " + (apellidos == null ? "" : apellidos)).trim();
    }
}
