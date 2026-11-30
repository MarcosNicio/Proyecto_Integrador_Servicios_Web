package com.veterinaria.common.util;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.draw.LineSeparator;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.awt.Color;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Genera los documentos PDF de la clínica con OpenPDF: la receta médica y el recibo (ticket) de pago.
 * <p>
 * Solo recibe datos ya armados y devuelve los bytes del PDF; no consulta la base de datos, así que se
 * puede probar sin ella. El membrete lleva los datos de la clínica configurados en {@code app.clinica.*}.
 */
@Component
public class PdfGenerador {

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color COLOR_CLINICA = new Color(0x1F, 0x5F, 0x8B);
    private static final Color COLOR_FILA = new Color(0xEE, 0xF3, 0xF7);

    private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, COLOR_CLINICA);
    private static final Font SUBTITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, COLOR_CLINICA);
    private static final Font NEGRITA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
    private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 10);
    private static final Font PEQUENA = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY);

    /** Datos de la clínica para el membrete. */
    public record DatosClinica(String nombre, String direccion, String telefono, String rfc) {
    }

    /** Datos de una receta médica. */
    public record RecetaPdf(DatosClinica clinica, String folio, LocalDateTime fechaEmision,
                            String nombreMascota, String especie, String raza, BigDecimal pesoKg,
                            String nombreCliente, String nombreVeterinario, String cedulaProfesional,
                            String motivoConsulta, String diagnostico, String medicamentosDosis,
                            String indicaciones, String observacionesPlan) {
    }

    /** Un renglón del ticket. */
    public record RenglonTicket(String descripcion, int cantidad, BigDecimal precioUnitario, BigDecimal subtotal) {
    }

    /** Datos de un recibo (ticket) de pago. */
    public record TicketPdf(DatosClinica clinica, String folio, LocalDateTime fechaPago,
                            String nombreCliente, String telefonoCliente, String direccionCliente,
                            String atendio, List<RenglonTicket> renglones,
                            BigDecimal subtotal, BigDecimal impuestos, BigDecimal total,
                            String metodoPago, BigDecimal montoPago, String referenciaPago,
                            BigDecimal totalPagado) {
    }

    /** Receta médica: membrete, veterinario con cédula, paciente, diagnóstico y dosificación. */
    public byte[] generarReceta(RecetaPdf r) {
        return construir(documento -> {
            membrete(documento, r.clinica(), "RECETA MÉDICA");
            documento.add(tabla2Columnas(
                    "Folio", r.folio(),
                    "Fecha", formatear(r.fechaEmision())));
            seccion(documento, "Paciente");
            documento.add(tabla2Columnas(
                    "Nombre", r.nombreMascota(),
                    "Especie", texto(r.especie()) + (r.raza() != null && !r.raza().isBlank() ? " (" + r.raza() + ")" : ""),
                    "Peso", r.pesoKg() == null ? "No registrado" : r.pesoKg().toPlainString() + " kg",
                    "Propietario", r.nombreCliente()));
            seccion(documento, "Médico veterinario");
            documento.add(tabla2Columnas(
                    "Nombre", r.nombreVeterinario(),
                    "Cédula profesional", r.cedulaProfesional() == null || r.cedulaProfesional().isBlank()
                            ? "No registrada" : r.cedulaProfesional()));
            seccion(documento, "Motivo de la consulta");
            parrafo(documento, r.motivoConsulta());
            seccion(documento, "Diagnóstico");
            parrafo(documento, r.diagnostico());
            seccion(documento, "Medicamentos y dosis");
            parrafo(documento, r.medicamentosDosis());
            if (r.indicaciones() != null && !r.indicaciones().isBlank()) {
                seccion(documento, "Indicaciones");
                parrafo(documento, r.indicaciones());
            }
            if (r.observacionesPlan() != null && !r.observacionesPlan().isBlank()) {
                seccion(documento, "Plan y observaciones");
                parrafo(documento, r.observacionesPlan());
            }
            documento.add(new Paragraph(" "));
            documento.add(new Paragraph("______________________________", NORMAL));
            documento.add(new Paragraph(r.nombreVeterinario() + " · Cédula " + texto(r.cedulaProfesional()), PEQUENA));
        });
    }

    /** Recibo de pago: folio, desglose de renglones, impuestos, forma de pago y datos del cliente. */
    public byte[] generarTicket(TicketPdf t) {
        return construir(documento -> {
            membrete(documento, t.clinica(), "RECIBO DE PAGO");
            documento.add(tabla2Columnas(
                    "Folio", t.folio(),
                    "Fecha de pago", formatear(t.fechaPago())));
            seccion(documento, "Cliente");
            documento.add(tabla2Columnas(
                    "Nombre", t.nombreCliente(),
                    "Teléfono", texto(t.telefonoCliente()),
                    "Dirección", texto(t.direccionCliente())));

            seccion(documento, "Detalle");
            PdfPTable tabla = new PdfPTable(new float[]{5f, 1.3f, 2f, 2f});
            tabla.setWidthPercentage(100);
            encabezado(tabla, "Concepto", Element.ALIGN_LEFT);
            encabezado(tabla, "Cant.", Element.ALIGN_CENTER);
            encabezado(tabla, "Precio", Element.ALIGN_RIGHT);
            encabezado(tabla, "Importe", Element.ALIGN_RIGHT);
            for (RenglonTicket renglon : t.renglones()) {
                celda(tabla, renglon.descripcion(), Element.ALIGN_LEFT, NORMAL);
                celda(tabla, String.valueOf(renglon.cantidad()), Element.ALIGN_CENTER, NORMAL);
                celda(tabla, dinero(renglon.precioUnitario()), Element.ALIGN_RIGHT, NORMAL);
                celda(tabla, dinero(renglon.subtotal()), Element.ALIGN_RIGHT, NORMAL);
            }
            documento.add(tabla);

            PdfPTable totales = new PdfPTable(new float[]{7f, 3.3f});
            totales.setWidthPercentage(100);
            totales.setSpacingBefore(6);
            filaTotal(totales, "Subtotal", dinero(t.subtotal()), NORMAL);
            filaTotal(totales, "IVA", dinero(t.impuestos()), NORMAL);
            filaTotal(totales, "TOTAL", dinero(t.total()), NEGRITA);
            documento.add(totales);

            seccion(documento, "Pago");
            documento.add(tabla2Columnas(
                    "Forma de pago", t.metodoPago(),
                    "Monto de este pago", dinero(t.montoPago()),
                    "Referencia", t.referenciaPago() == null || t.referenciaPago().isBlank() ? "—" : t.referenciaPago(),
                    "Total pagado de la orden", dinero(t.totalPagado()),
                    "Lo atendió", texto(t.atendio())));
            documento.add(new Paragraph(" "));
            documento.add(new Paragraph("Gracias por su preferencia.", PEQUENA));
        });
    }

    // ----- Construcción -----

    /** Cuerpo del documento: recibe el {@link Document} ya abierto. */
    @FunctionalInterface
    private interface Contenido {
        void escribir(Document documento) throws DocumentException;
    }

    private byte[] construir(Contenido contenido) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document(PageSize.A4, 40, 40, 40, 40);
        try {
            PdfWriter.getInstance(documento, salida);
            documento.open();
            contenido.escribir(documento);
        } catch (DocumentException e) {
            throw new IllegalStateException("No se pudo generar el PDF", e);
        } finally {
            if (documento.isOpen()) {
                documento.close();
            }
        }
        return salida.toByteArray();
    }

    private void membrete(Document documento, DatosClinica clinica, String titulo) throws DocumentException {
        Paragraph nombre = new Paragraph(clinica.nombre(), TITULO);
        nombre.setAlignment(Element.ALIGN_CENTER);
        documento.add(nombre);
        Paragraph datos = new Paragraph(clinica.direccion() + " · Tel. " + clinica.telefono() + " · " + clinica.rfc(), PEQUENA);
        datos.setAlignment(Element.ALIGN_CENTER);
        documento.add(datos);
        documento.add(new Chunk(new LineSeparator(1f, 100f, COLOR_CLINICA, Element.ALIGN_CENTER, -2)));
        Paragraph encabezado = new Paragraph(titulo, SUBTITULO);
        encabezado.setAlignment(Element.ALIGN_CENTER);
        encabezado.setSpacingBefore(8);
        encabezado.setSpacingAfter(8);
        documento.add(encabezado);
    }

    private void seccion(Document documento, String titulo) throws DocumentException {
        Paragraph p = new Paragraph(titulo, SUBTITULO);
        p.setSpacingBefore(10);
        p.setSpacingAfter(3);
        documento.add(p);
    }

    private void parrafo(Document documento, String contenido) throws DocumentException {
        documento.add(new Paragraph(texto(contenido), NORMAL));
    }

    /** Tabla de pares etiqueta/valor; recibe pares consecutivos (etiqueta, valor, etiqueta, valor...). */
    private PdfPTable tabla2Columnas(String... pares) {
        PdfPTable tabla = new PdfPTable(new float[]{3f, 7f});
        tabla.setWidthPercentage(100);
        for (int i = 0; i < pares.length; i += 2) {
            PdfPCell etiqueta = new PdfPCell(new Phrase(pares[i], NEGRITA));
            PdfPCell valor = new PdfPCell(new Phrase(texto(pares[i + 1]), NORMAL));
            for (PdfPCell c : new PdfPCell[]{etiqueta, valor}) {
                c.setBorder(Rectangle.BOTTOM);
                c.setBorderColor(Color.LIGHT_GRAY);
                c.setPadding(4);
            }
            tabla.addCell(etiqueta);
            tabla.addCell(valor);
        }
        return tabla;
    }

    private void encabezado(PdfPTable tabla, String texto, int alineacion) {
        PdfPCell c = new PdfPCell(new Phrase(texto, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE)));
        c.setBackgroundColor(COLOR_CLINICA);
        c.setHorizontalAlignment(alineacion);
        c.setPadding(5);
        c.setBorder(Rectangle.NO_BORDER);
        tabla.addCell(c);
    }

    private void celda(PdfPTable tabla, String texto, int alineacion, Font fuente) {
        PdfPCell c = new PdfPCell(new Phrase(texto(texto), fuente));
        c.setHorizontalAlignment(alineacion);
        c.setPadding(4);
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(Color.LIGHT_GRAY);
        if (tabla.getRows().size() % 2 == 0) {
            c.setBackgroundColor(COLOR_FILA);
        }
        tabla.addCell(c);
    }

    private void filaTotal(PdfPTable tabla, String etiqueta, String valor, Font fuente) {
        PdfPCell e = new PdfPCell(new Phrase(etiqueta, fuente));
        PdfPCell v = new PdfPCell(new Phrase(valor, fuente));
        e.setHorizontalAlignment(Element.ALIGN_RIGHT);
        v.setHorizontalAlignment(Element.ALIGN_RIGHT);
        e.setBorder(Rectangle.NO_BORDER);
        v.setBorder(Rectangle.NO_BORDER);
        tabla.addCell(e);
        tabla.addCell(v);
    }

    private String dinero(BigDecimal valor) {
        return valor == null ? "$0.00" : String.format(Locale.US, "$%,.2f", valor);
    }

    private String formatear(LocalDateTime fecha) {
        return fecha == null ? "—" : fecha.format(FECHA_HORA);
    }

    private String texto(String valor) {
        return valor == null || valor.isBlank() ? "—" : valor;
    }
}
