package com.munaqfit.backend.service;

import com.munaqfit.backend.dto.TicketDTO;
import com.munaqfit.backend.dto.TicketDTO.ItemTicketDTO;
import com.munaqfit.backend.exception.CustomExceptions.DuplicateException;
import com.munaqfit.backend.exception.CustomExceptions.ForbiddenException;
import com.munaqfit.backend.exception.CustomExceptions.NotFoundException;
import com.munaqfit.backend.exception.CustomExceptions.UnauthorizedException;
import com.munaqfit.backend.model.DetalleVenta;
import com.munaqfit.backend.model.Pago;
import com.munaqfit.backend.model.Usuario;
import com.munaqfit.backend.model.Venta;
import com.munaqfit.backend.repository.DetalleVentaRepository;
import com.munaqfit.backend.repository.PagoRepository;
import com.munaqfit.backend.repository.UsuarioRepository;
import com.munaqfit.backend.repository.VentaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketService {

    public static final String LEYENDA_SANDBOX =
            "Sandbox / demostración — ticket interno, no comprobante tributario";

    private static final DateTimeFormatter FORMATO_FECHA_TICKET =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final VentaRepository ventaRepository;
    private final PagoRepository pagoRepository;
    private final DetalleVentaRepository detalleVentaRepository;
    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public TicketDTO obtenerTicket(Long ventaId, String dniAutenticado) {
        Usuario solicitante = usuarioRepository.findByDni(dniAutenticado)
                .orElseThrow(() -> new UnauthorizedException("Sesion no valida"));

        Venta venta = ventaRepository.findById(ventaId)
                .orElseThrow(() -> new NotFoundException("Venta no encontrada"));

        validarPermisoAcceso(solicitante, venta);

        if (venta.getEstado() != Venta.EstadoVenta.PAGADO) {
            throw new DuplicateException("Solo se puede generar ticket de ventas pagadas.");
        }

        Pago pago = pagoRepository.findByVentaId(venta.getId())
                .filter(p -> p.getEstado() == Pago.EstadoPago.COMPLETADO)
                .orElseThrow(() -> new DuplicateException("La venta aun no registra un pago completado."));

        List< DetalleVenta > detalles = detalleVentaRepository.findByVentaId(venta.getId());
        List< ItemTicketDTO > items = detalles.stream()
                .map(d -> new ItemTicketDTO(
                        d.getBebida() != null ? d.getBebida().getNombre() : "Producto",
                        d.getCantidad(),
                        d.getPrecioUnitario(),
                        d.getSubtotal()
                ))
                .toList();

        return new TicketDTO(
                venta.getId(),
                venta.getNumeroPedido(),
                pago.getFechaPago(),
                true,
                pago.getTipoPago() != null ? pago.getTipoPago().name() : null,
                pago.getNumeroOperacion(),
                items,
                venta.getSubtotal(),
                venta.getIgvTasa(),
                venta.getIgv(),
                venta.getTotal(),
                venta.getDescuento()
        );
    }

    @Transactional(readOnly = true)
    public String generarHtmlImpresion(Long ventaId, String dniAutenticado) {
        TicketDTO ticket = obtenerTicket(ventaId, dniAutenticado);

        String numeroPedidoEsc = escaparHtml(ticket.numeroPedido());
        String fechaPagoEsc = ticket.fechaPago() != null
                ? escaparHtml(ticket.fechaPago().format(FORMATO_FECHA_TICKET))
                : "-";
        String tipoPagoEsc = escaparHtml(ticket.tipoPago() != null ? ticket.tipoPago() : "-");
        String numOpEsc = escaparHtml(ticket.numeroOperacion());
        String leyendaEsc = escaparHtml(LEYENDA_SANDBOX);

        BigDecimal porcentajeIgv = (ticket.igvTasa() != null ? ticket.igvTasa() : BigDecimal.ZERO)
                .multiply(new BigDecimal("100"))
                .setScale(0, RoundingMode.HALF_UP);

        StringBuilder filasHtml = new StringBuilder();
        for (ItemTicketDTO item : ticket.items()) {
            String nombreEsc = escaparHtml(item.nombre());
            int cant = item.cantidad() != null ? item.cantidad() : 0;
            String unitario = formatearMonto(item.precioUnitario());
            String subItem = formatearMonto(item.subtotal());

            filasHtml.append("<tr>")
                    .append("<td class=\"col-cant\">").append(cant).append("</td>")
                    .append("<td class=\"col-desc\">").append(nombreEsc)
                    .append("<div class=\"unit\">S/ ").append(unitario).append(" c/u</div></td>")
                    .append("<td class=\"col-imp\">S/ ").append(subItem).append("</td>")
                    .append("</tr>\n");
        }

        String filaOperacion = (numOpEsc != null && !numOpEsc.isBlank())
                ? "<div><strong>Nro. Operaci&oacute;n:</strong> " + numOpEsc + "</div>"
                : "";

        return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>Ticket %s - MunaqFit</title>
                    <style>
                        * { box-sizing: border-box; margin: 0; padding: 0; }
                        body {
                            font-family: 'Courier New', Courier, monospace;
                            color: #111;
                            background: #fff;
                            width: 80mm;
                            max-width: 100%%;
                            margin: 0 auto;
                            padding: 12px 10px;
                            font-size: 12px;
                            line-height: 1.4;
                        }
                        .center { text-align: center; }
                        .brand { font-size: 16px; font-weight: bold; letter-spacing: 1px; }
                        .subtitle { font-size: 11px; color: #333; margin-top: 2px; }
                        .divider { border-top: 1px dashed #444; margin: 8px 0; }
                        .meta div { margin-bottom: 2px; }
                        table { width: 100%%; border-collapse: collapse; margin: 6px 0; }
                        th { text-align: left; border-bottom: 1px dashed #444; padding-bottom: 4px; font-size: 11px; }
                        td { padding: 4px 0; vertical-align: top; }
                        .col-cant { width: 14%%; }
                        .col-desc { width: 58%%; word-break: break-word; }
                        .col-imp, th.col-imp { width: 28%%; text-align: right; }
                        .unit { font-size: 10px; color: #555; }
                        .totales { width: 100%%; margin-top: 4px; }
                        .totales td { padding: 2px 0; }
                        .totales .label { text-align: right; padding-right: 8px; }
                        .totales .val { text-align: right; width: 32%%; }
                        .totales .total-row td { font-weight: bold; font-size: 14px; border-top: 1px dashed #444; padding-top: 6px; }
                        .sandbox-box {
                            margin-top: 10px;
                            padding: 6px;
                            border: 1px dashed #444;
                            text-align: center;
                            font-size: 11px;
                            font-weight: bold;
                        }
                        @media print {
                            body { width: 80mm; margin: 0; padding: 6px; }
                        }
                    </style>
                </head>
                <body>
                    <div class="center">
                        <div class="brand">MUNAQFIT</div>
                        <div class="subtitle">Ticket Interno de Venta</div>
                    </div>
                    <div class="divider"></div>
                    <div class="meta">
                        <div><strong>Pedido:</strong> %s</div>
                        <div><strong>Fecha Pago:</strong> %s</div>
                        <div><strong>M&eacute;todo Pago:</strong> %s</div>
                        %s
                    </div>
                    <div class="divider"></div>
                    <table>
                        <thead>
                            <tr>
                                <th class="col-cant">Cant</th>
                                <th class="col-desc">Descripci&oacute;n</th>
                                <th class="col-imp">Importe</th>
                            </tr>
                        </thead>
                        <tbody>
                            %s
                        </tbody>
                    </table>
                    <div class="divider"></div>
                    <table class="totales">
                        <tr>
                            <td class="label">Subtotal neto:</td>
                            <td class="val">S/ %s</td>
                        </tr>
                        <tr>
                            <td class="label">Descuento aplicado:</td>
                            <td class="val">S/ %s</td>
                        </tr>
                        <tr>
                            <td class="label">IGV (%s%%):</td>
                            <td class="val">S/ %s</td>
                        </tr>
                        <tr class="total-row">
                            <td class="label">TOTAL:</td>
                            <td class="val">S/ %s</td>
                        </tr>
                    </table>
                    <div class="sandbox-box">%s</div>
                </body>
                </html>
                """.formatted(
                numeroPedidoEsc,
                numeroPedidoEsc,
                fechaPagoEsc,
                tipoPagoEsc,
                filaOperacion,
                filasHtml.toString(),
                formatearMonto(ticket.subtotal()),
                formatearMonto(ticket.descuento()),
                porcentajeIgv.toPlainString(),
                formatearMonto(ticket.igv()),
                formatearMonto(ticket.total()),
                leyendaEsc
        );
    }

    private void validarPermisoAcceso(Usuario solicitante, Venta venta) {
        if (solicitante.getRol() == Usuario.Rol.ADMIN) {
            return;
        }
        if (venta.getUsuario() == null || !venta.getUsuario().getId().equals(solicitante.getId())) {
            throw new ForbiddenException("No tienes permiso para acceder al ticket de esta venta.");
        }
    }

    private String formatearMonto(BigDecimal monto) {
        return (monto != null ? monto : BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString();
    }

    static String escaparHtml(String texto) {
        if (texto == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(texto.length() + 16);
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#x27;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}