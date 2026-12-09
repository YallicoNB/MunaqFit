package com.munaqfit.backend.service;

import com.munaqfit.backend.dto.TicketDTO;
import com.munaqfit.backend.exception.CustomExceptions.DuplicateException;
import com.munaqfit.backend.exception.CustomExceptions.ForbiddenException;
import com.munaqfit.backend.exception.CustomExceptions.NotFoundException;
import com.munaqfit.backend.model.Bebida;
import com.munaqfit.backend.model.DetalleVenta;
import com.munaqfit.backend.model.Pago;
import com.munaqfit.backend.model.Usuario;
import com.munaqfit.backend.model.Venta;
import com.munaqfit.backend.repository.DetalleVentaRepository;
import com.munaqfit.backend.repository.PagoRepository;
import com.munaqfit.backend.repository.UsuarioRepository;
import com.munaqfit.backend.repository.VentaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock private VentaRepository ventaRepository;
    @Mock private PagoRepository pagoRepository;
    @Mock private DetalleVentaRepository detalleVentaRepository;
    @Mock private UsuarioRepository usuarioRepository;

    private TicketService ticketService;
    private Usuario admin;
    private Usuario dueno;
    private Usuario otroEmpleado;
    private Venta ventaPagada;
    private Pago pagoCompletado;

    @BeforeEach
    void setUp() {
        ticketService = new TicketService(ventaRepository, pagoRepository, detalleVentaRepository, usuarioRepository);

        admin = new Usuario();
        admin.setId(1L);
        admin.setDni("12345678");
        admin.setRol(Usuario.Rol.ADMIN);

        dueno = new Usuario();
        dueno.setId(2L);
        dueno.setDni("87654321");
        dueno.setRol(Usuario.Rol.EMPLEADO);

        otroEmpleado = new Usuario();
        otroEmpleado.setId(3L);
        otroEmpleado.setDni("11111111");
        otroEmpleado.setRol(Usuario.Rol.EMPLEADO);

        ventaPagada = new Venta();
        ventaPagada.setId(10L);
        ventaPagada.setUsuario(dueno);
        ventaPagada.setNumeroPedido("PED-20261206-0001");
        ventaPagada.setSubtotal(new BigDecimal("16.00"));
        ventaPagada.setIgvTasa(new BigDecimal("0.1800"));
        ventaPagada.setIgv(new BigDecimal("2.88"));
        ventaPagada.setTotal(new BigDecimal("18.88"));
        ventaPagada.setEstado(Venta.EstadoVenta.PAGADO);

        pagoCompletado = new Pago();
        pagoCompletado.setId(50L);
        pagoCompletado.setVenta(ventaPagada);
        pagoCompletado.setTipoPago(Pago.TipoPago.YAPE);
        pagoCompletado.setNumeroOperacion("ORD-12345");
        pagoCompletado.setFechaPago(LocalDateTime.of(2026, 12, 6, 10, 15, 0));
        pagoCompletado.setEstado(Pago.EstadoPago.COMPLETADO);
    }

    @Test
    void conservaImportesEIgvHistoricosYEscapaHtmlContraXss() {
        Bebida bebidaConNombreMalicioso = new Bebida();
        bebidaConNombreMalicioso.setNombre("<script>alert('xss')</script>Atomic & Fit");
        // Aunque el catalogo actual haya subido a 99.00, el ticket debe usar el historico (16.00)
        bebidaConNombreMalicioso.setPrecio(new BigDecimal("99.00"));

        DetalleVenta det = new DetalleVenta();
        det.setBebida(bebidaConNombreMalicioso);
        det.setCantidad(1);
        det.setPrecioUnitario(new BigDecimal("16.00"));
        det.setSubtotal(new BigDecimal("16.00"));

        when(usuarioRepository.findByDni("87654321")).thenReturn(Optional.of(dueno));
        when(ventaRepository.findById(10L)).thenReturn(Optional.of(ventaPagada));
        when(pagoRepository.findByVentaId(10L)).thenReturn(Optional.of(pagoCompletado));
        when(detalleVentaRepository.findByVentaId(10L)).thenReturn(List.of(det));

        TicketDTO json = ticketService.obtenerTicket(10L, "87654321");
        assertThat(json.subtotal()).isEqualByComparingTo("16.00");
        assertThat(json.igvTasa()).isEqualByComparingTo("0.1800");
        assertThat(json.igv()).isEqualByComparingTo("2.88");
        assertThat(json.total()).isEqualByComparingTo("18.88");
        assertThat(json.sandbox()).isTrue();

        String html = ticketService.generarHtmlImpresion(10L, "87654321");
        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("&lt;script&gt;alert(&#x27;xss&#x27;)&lt;/script&gt;Atomic &amp; Fit");
        assertThat(html).contains("Sandbox / demostración — ticket interno, no comprobante tributario");
    }

    @Test
    void validaPermisosAdminVsEmpleado403Inexistente404EImpaga409() {
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(admin));
        when(usuarioRepository.findByDni("11111111")).thenReturn(Optional.of(otroEmpleado));
        when(usuarioRepository.findByDni("87654321")).thenReturn(Optional.of(dueno));

        // 404 inexistente
        when(ventaRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> ticketService.obtenerTicket(999L, "12345678"))
                .isInstanceOf(NotFoundException.class);

        // 403 empleado ajeno
        when(ventaRepository.findById(10L)).thenReturn(Optional.of(ventaPagada));
        assertThatThrownBy(() -> ticketService.obtenerTicket(10L, "11111111"))
                .isInstanceOf(ForbiddenException.class);

        // 200 ADMIN puede ver venta de cualquier empleado
        when(pagoRepository.findByVentaId(10L)).thenReturn(Optional.of(pagoCompletado));
        when(detalleVentaRepository.findByVentaId(10L)).thenReturn(List.of());
        assertThat(ticketService.obtenerTicket(10L, "12345678").ventaId()).isEqualTo(10L);

        // 409 venta pendiente / impaga
        ventaPagada.setEstado(Venta.EstadoVenta.PENDIENTE);
        assertThatThrownBy(() -> ticketService.obtenerTicket(10L, "87654321"))
                .isInstanceOf(DuplicateException.class);
    }
}