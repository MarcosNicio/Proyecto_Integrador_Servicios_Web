package com.veterinaria.common.util;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.veterinaria.common.util.PdfGenerador.DatosClinica;
import com.veterinaria.common.util.PdfGenerador.RecetaPdf;
import com.veterinaria.common.util.PdfGenerador.RenglonTicket;
import com.veterinaria.common.util.PdfGenerador.TicketPdf;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Pruebas del generador de PDFs sin base de datos: el archivo es un PDF válido y su texto trae los datos esperados.
class PdfGeneradorTest {

    private static final DatosClinica CLINICA = new DatosClinica("Clínica Patitas", "Av. Reforma 100", "5551234567", "CPA010101ABC");
    private final PdfGenerador generador = new PdfGenerador();

    @Test
    void laRecetaEsUnPdfConMembreteVeterinarioPacienteYDosificacion() throws IOException {
        byte[] pdf = generador.generarReceta(new RecetaPdf(CLINICA, "REC-000012", LocalDateTime.of(2031, 6, 9, 10, 30),
                "Firulais", "Perro", "Labrador", new BigDecimal("12.40"), "Ana López", "Laura Zamora", "CED-998877",
                "Vómito desde ayer", "Gastroenteritis leve", "Metronidazol 250 mg cada 12 h por 5 días",
                "Darlo con comida", "Dieta blanda tres días"));

        String texto = texto(pdf);
        assertTrue(new String(pdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF"), "debe empezar con la firma PDF");
        for (String esperado : new String[]{"Clínica Patitas", "RECETA MÉDICA", "REC-000012", "09/06/2031 10:30",
                "Firulais", "Perro (Labrador)", "12.40 kg", "Ana López", "Laura Zamora", "CED-998877",
                "Vómito desde ayer", "Gastroenteritis leve", "Metronidazol 250 mg cada 12 h por 5 días",
                "Darlo con comida", "Dieta blanda tres días"}) {
            assertTrue(texto.contains(esperado), "falta en la receta: " + esperado + "\n" + texto);
        }
    }

    @Test
    void laRecetaSinDatosOpcionalesNoRompeNiMuestraNulos() throws IOException {
        byte[] pdf = generador.generarReceta(new RecetaPdf(CLINICA, "REC-000001", LocalDateTime.of(2031, 6, 9, 10, 30),
                "Michi", "Gato", null, null, "Beto Pérez", "Laura Zamora", null,
                "Revisión", "Sano", "Ninguno", null, null));

        String texto = texto(pdf);
        assertTrue(texto.contains("No registrado"), "peso y cédula sin dato");
        assertTrue(texto.contains("No registrada"));
        assertTrue(!texto.contains("null"), "no debe imprimirse 'null'");
        assertTrue(!texto.contains("Indicaciones"), "sin indicaciones no aparece su sección");
    }

    @Test
    void elTicketTrae_FolioRenglonesImpuestosFormaDePagoYTotales() throws IOException {
        byte[] pdf = generador.generarTicket(new TicketPdf(CLINICA, "REC-20310609-0001", LocalDateTime.of(2031, 6, 9, 11, 0),
                "Ana López", "5551000001", "Calle 1 #20", "Pedro Cajero",
                List.of(new RenglonTicket("Consulta general", 1, new BigDecimal("400.00"), new BigDecimal("400.00")),
                        new RenglonTicket("Suero fisiológico", 2, new BigDecimal("50.00"), new BigDecimal("100.00"))),
                new BigDecimal("500.00"), new BigDecimal("80.00"), new BigDecimal("580.00"),
                "EFECTIVO", new BigDecimal("580.00"), null, new BigDecimal("580.00")));

        String texto = texto(pdf);
        for (String esperado : new String[]{"Clínica Patitas", "CPA010101ABC", "RECIBO DE PAGO", "REC-20310609-0001",
                "09/06/2031 11:00", "Ana López", "Calle 1 #20", "Consulta general", "Suero fisiológico",
                "$400.00", "$100.00", "$500.00", "$80.00", "$580.00", "EFECTIVO", "Pedro Cajero", "Gracias por su preferencia"}) {
            assertTrue(texto.contains(esperado), "falta en el ticket: " + esperado + "\n" + texto);
        }
    }

    @Test
    void unTicketConMuchosRenglonesOcupaVariasPaginas() throws IOException {
        List<RenglonTicket> muchos = new java.util.ArrayList<>();
        for (int i = 1; i <= 80; i++) {
            muchos.add(new RenglonTicket("Producto número " + i, 1, new BigDecimal("10.00"), new BigDecimal("10.00")));
        }
        byte[] pdf = generador.generarTicket(new TicketPdf(CLINICA, "REC-X", LocalDateTime.now(), "Ana", null, null, null,
                muchos, new BigDecimal("800.00"), new BigDecimal("128.00"), new BigDecimal("928.00"),
                "TARJETA", new BigDecimal("928.00"), "AUT-1", new BigDecimal("928.00")));

        PdfReader lector = new PdfReader(pdf);
        try {
            assertTrue(lector.getNumberOfPages() > 1, "80 renglones no caben en una página");
        } finally {
            lector.close();
        }
        assertTrue(texto(pdf).contains("Producto número 80"));
    }

    private String texto(byte[] pdf) throws IOException {
        PdfReader lector = new PdfReader(pdf);
        try {
            PdfTextExtractor extractor = new PdfTextExtractor(lector);
            StringBuilder texto = new StringBuilder();
            for (int pagina = 1; pagina <= lector.getNumberOfPages(); pagina++) {
                texto.append(extractor.getTextFromPage(pagina)).append('\n');
            }
            assertEquals(texto.toString().isBlank(), false, "el PDF no tiene texto");
            return texto.toString();
        } finally {
            lector.close();
        }
    }
}
