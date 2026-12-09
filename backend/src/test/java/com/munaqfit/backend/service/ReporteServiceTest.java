package com.munaqfit.backend.service;
import com.munaqfit.backend.dto.RankingBebidaDTO;
import com.munaqfit.backend.model.*;
import com.munaqfit.backend.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class ReporteServiceTest {
    @Mock VentaRepository ventaRepository;@Mock ProductoRepository productoRepository;
    @Mock DetalleVentaRepository detalleVentaRepository;@Mock PagoRepository pagoRepository;
    @InjectMocks ReporteService service;
    LocalDateTime inicio=LocalDateTime.of(2026,12,1,0,0),fin=inicio.plusDays(2);
    @Test void rankingAsignaPosicionYPorcentajeSegunUnidades(){
        var a=new RankingBebidaDTO(1L,"Atomic",3L,new BigDecimal("48"));
        var b=new RankingBebidaDTO(2L,"Detox",1L,new BigDecimal("16"));
        when(detalleVentaRepository.findRankingBebidas(inicio,fin,Venta.EstadoVenta.PAGADO)).thenReturn(List.of(a,b));
        var r=service.obtenerRankingBebidas(inicio,fin);
        assertThat(r.get(0).getPosicion()).isEqualTo(1);assertThat(r.get(0).getPorcentajeTotal()).isEqualTo(75d);
        assertThat(r.get(1).getPosicion()).isEqualTo(2);assertThat(r.get(1).getPorcentajeTotal()).isEqualTo(25d);
    }
    @Test void reporteVacioNoDividePorCeroNiInventaVentas(){
        when(ventaRepository.findByFechaHoraBetween(inicio,inicio.plusHours(2))).thenReturn(List.of());
        when(detalleVentaRepository.findRankingBebidas(inicio,inicio.plusHours(2),Venta.EstadoVenta.PAGADO)).thenReturn(List.of());
        var r=service.generarReporteVentas(inicio,inicio.plusHours(2));
        assertThat(r.getTotalIngresos()).isEqualByComparingTo("0");assertThat(r.getTotalTransacciones()).isZero();
        assertThat(r.getPromedioDiario()).isEqualByComparingTo("0");assertThat(r.getProductoMasVendido()).isEqualTo("Sin ventas registradas");
        assertThat(r.getIngresosPorMetodoPago()).isEmpty();
    }
    @Test void consolidadoCuentaSoloPagadasYSeparaMetodos(){
        Venta pagada=new Venta();pagada.setEstado(Venta.EstadoVenta.PAGADO);Venta pendiente=new Venta();pendiente.setEstado(Venta.EstadoVenta.PENDIENTE);
        when(ventaRepository.findByFechaHoraBetween(inicio,fin)).thenReturn(List.of(pagada,pendiente));
        when(ventaRepository.sumVentasEnRangoYEstado(inicio,fin,Venta.EstadoVenta.PAGADO)).thenReturn(new BigDecimal("80"));
        when(detalleVentaRepository.findRankingBebidas(inicio,fin,Venta.EstadoVenta.PAGADO)).thenReturn(List.of(new RankingBebidaDTO(1L,"Atomic",5L,new BigDecimal("80"))));
        when(pagoRepository.ingresosPorMetodoPago(inicio,fin,Pago.EstadoPago.COMPLETADO)).thenReturn(List.<Object[]>of(new Object[]{Pago.TipoPago.EFECTIVO,new BigDecimal("80")},new Object[]{Pago.TipoPago.YAPE,null}));
        var r=service.generarReporteVentas(inicio,fin);
        assertThat(r.getTotalTransacciones()).isEqualTo(1);assertThat(r.getPromedioDiario()).isEqualByComparingTo("40");
        assertThat(r.getProductoMasVendido()).isEqualTo("Atomic");assertThat(r.getIngresosPorMetodoPago()).containsEntry("EFECTIVO",new BigDecimal("80")).containsEntry("YAPE",BigDecimal.ZERO);
    }
    @Test void rankingSinCantidadesNoDevuelveNan(){
        var a=new RankingBebidaDTO(1L,"QA",null,BigDecimal.ZERO);
        when(detalleVentaRepository.findRankingBebidas(inicio,fin,Venta.EstadoVenta.PAGADO)).thenReturn(List.of(a));
        assertThat(service.obtenerRankingBebidas(inicio,fin).get(0).getPorcentajeTotal()).isZero();
    }
}
