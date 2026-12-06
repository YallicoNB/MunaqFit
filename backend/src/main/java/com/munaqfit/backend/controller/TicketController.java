package com.munaqfit.backend.controller;

import com.munaqfit.backend.dto.TicketDTO;
import com.munaqfit.backend.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/empleado/ventas")
@PreAuthorize("hasAnyRole('ADMIN','EMPLEADO')")
@RequiredArgsConstructor
@Tag(name = "Ventas - Ticket Interno", description = "Consulta JSON y vista HTML imprimible de tickets internos de ventas pagadas")
public class TicketController {

    private final TicketService ticketService;

    @Operation(summary = "Obtiene el ticket interno en formato JSON de una venta pagada")
    @GetMapping("/{id}/ticket")
    public ResponseEntity< TicketDTO > obtenerTicket(@PathVariable Long id,
                                                     Authentication authentication) {
        return ResponseEntity.ok(ticketService.obtenerTicket(id, authentication.getName()));
    }

    @Operation(summary = "Genera el HTML limpio listo para impresion del ticket interno")
    @GetMapping(value = "/{id}/ticket/imprimir", produces = "text/html;charset=UTF-8")
    public ResponseEntity< String > imprimirTicket(@PathVariable Long id,
                                                   Authentication authentication) {
        String html = ticketService.generarHtmlImpresion(id, authentication.getName());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/html;charset=UTF-8"))
                .body(html);
    }
}