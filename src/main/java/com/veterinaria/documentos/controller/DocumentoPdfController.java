package com.veterinaria.documentos.controller;

import com.veterinaria.documentos.service.DocumentoPdfService;
import com.veterinaria.documentos.service.DocumentoPdfService.Documento;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Descarga de la receta médica y del recibo de pago en PDF. Responden {@code application/pdf} y se
 * muestran en el navegador (disposición {@code inline}).
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Documentos PDF", description = "Receta médica y recibo de pago en PDF")
public class DocumentoPdfController {

    private final DocumentoPdfService documentoService;

    @GetMapping(value = "/api/recetas/{idReceta}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'VETERINARIO', 'CLIENTE')")
    @Operation(summary = "Receta médica en PDF",
            description = "Membrete de la clínica, veterinario con cédula, paciente, diagnóstico y dosificación. "
                    + "Un cliente solo descarga las recetas de sus mascotas; el cajero no tiene acceso.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "PDF de la receta"),
            @ApiResponse(responseCode = "401", description = "Sin sesión"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso o receta de otro cliente"),
            @ApiResponse(responseCode = "404", description = "Receta inexistente")
    })
    public ResponseEntity<byte[]> receta(@PathVariable Integer idReceta) {
        return pdf(documentoService.receta(idReceta));
    }

    @GetMapping(value = "/api/pagos/{idPago}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'CAJERO', 'CLIENTE')")
    @Operation(summary = "Recibo de pago en PDF",
            description = "Folio, desglose de renglones, IVA, forma de pago y datos del cliente. La orden debe estar "
                    + "liquidada (PAGADA). Un cliente solo descarga los recibos de sus órdenes; el veterinario no tiene acceso.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "PDF del recibo"),
            @ApiResponse(responseCode = "401", description = "Sin sesión"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso o pago de otro cliente"),
            @ApiResponse(responseCode = "404", description = "Pago inexistente"),
            @ApiResponse(responseCode = "409", description = "La orden todavía no está liquidada")
    })
    public ResponseEntity<byte[]> ticket(@PathVariable Integer idPago, Authentication authentication) {
        return pdf(documentoService.ticketPago(idPago, authentication));
    }

    private ResponseEntity<byte[]> pdf(Documento documento) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(documento.nombreArchivo()).build().toString())
                .body(documento.contenido());
    }
}
