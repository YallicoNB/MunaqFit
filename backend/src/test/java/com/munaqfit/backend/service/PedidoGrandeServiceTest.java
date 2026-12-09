package com.munaqfit.backend.service;

import com.munaqfit.backend.dto.CheckoutDTO;
import com.munaqfit.backend.dto.PedidoGrandeEvaluacionRequest;
import com.munaqfit.backend.dto.PedidoGrandeEvaluacionRequest.DetalleEvaluacion;
import com.munaqfit.backend.dto.PedidoGrandeEvaluacionResponse;
import com.munaqfit.backend.exception.CustomExceptions.BadRequestException;
import com.munaqfit.backend.exception.CustomExceptions.DuplicateException;
import com.munaqfit.backend.exception.CustomExceptions.NotFoundException;
import com.munaqfit.backend.model.Bebida;
import com.munaqfit.backend.model.Parametro;
import com.munaqfit.backend.repository.BebidaRepository;
import com.munaqfit.backend.repository.ParametroRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PedidoGrandeServiceTest {

    @Mock
    private BebidaRepository bebidaRepository;

    @Mock
    private ParametroRepository parametroRepository;

    private PedidoGrandeService service;
    private Bebida atomic;
    private Bebida power;

    @BeforeEach
    void setUp() {
        IgvService igvService = new IgvService(parametroRepository);
        service = new PedidoGrandeService(bebidaRepository, parametroRepository, igvService);

        atomic = new Bebida();
        atomic.setId(1L);
        atomic.setNombre("Atomic");
        atomic.setPrecio(new BigDecimal("16.00"));
        atomic.setActivo(true);

        power = new Bebida();
        power.setId(2L);
        power.setNombre("Power");
        power.setPrecio(new BigDecimal("20.00"));
        power.setActivo(true);

        lenient().when(parametroRepository.findByCodigo("IGV")).thenReturn(Optional.of(param("IGV", "0.18")));
    }

    private Parametro param(String codigo, String valor) {
        Parametro p = new Parametro();
        p.setCodigo(codigo);
        p.setValor(valor);
        return p;
    }

    @Test
    void sinUmbralesConfiguradosQuedaDesactivado() {
        when(bebidaRepository.findById(1L)).thenReturn(Optional.of(atomic));
        when(parametroRepository.findByCodigo("PEDIDO_GRANDE_CANTIDAD")).thenReturn(Optional.empty());
        when(parametroRepository.findByCodigo("PEDIDO_GRANDE_TOTAL")).thenReturn(Optional.empty());

        PedidoGrandeEvaluacionResponse res = service.evaluar(
                new PedidoGrandeEvaluacionRequest(List.of(new DetalleEvaluacion(1L, 50))));

        assertThat(res.requiereCoordinacion()).isFalse();
        assertThat(res.mensaje()).isNull();
        assertThat(res.contactoUrl()).isNull();
        assertThat(res.cantidadTotal()).isEqualTo(50);
    }

    @Test
    void evaluaDebajoEnElLimiteYPorEncimaDeCantidadYTotalConCombinacionDeBebidas() {
        when(bebidaRepository.findById(1L)).thenReturn(Optional.of(atomic)); // 16.00 + IGV = 18.88
        when(bebidaRepository.findById(2L)).thenReturn(Optional.of(power));  // 20.00 + IGV = 23.60
        when(parametroRepository.findByCodigo("PEDIDO_GRANDE_CANTIDAD")).thenReturn(Optional.of(param("PEDIDO_GRANDE_CANTIDAD", "10")));
        when(parametroRepository.findByCodigo("PEDIDO_GRANDE_TOTAL")).thenReturn(Optional.of(param("PEDIDO_GRANDE_TOTAL", "200.00")));
        when(parametroRepository.findByCodigo("CONTACTO_PEDIDOS_URL")).thenReturn(Optional.of(param("CONTACTO_PEDIDOS_URL", "https://wa.me/51999888777")));

        // 1) Por debajo: 4 Atomic + 4 Power = 8 unidades, subtotal = 144.00, total con IGV = 169.92 (< 10 y < 200)
        PedidoGrandeEvaluacionResponse debajo = service.evaluar(new PedidoGrandeEvaluacionRequest(List.of(
                new DetalleEvaluacion(1L, 4),
                new DetalleEvaluacion(2L, 4)
        )));
        assertThat(debajo.requiereCoordinacion()).isFalse();
        assertThat(debajo.mensaje()).isNull();
        assertThat(debajo.contactoUrl()).isNull();
        assertThat(debajo.cantidadTotal()).isEqualTo(8);

        // 2) En el limite exacto de cantidad: 6 Atomic + 4 Power = 10 unidades
        PedidoGrandeEvaluacionResponse limiteCantidad = service.evaluar(new PedidoGrandeEvaluacionRequest(List.of(
                new DetalleEvaluacion(1L, 6),
                new DetalleEvaluacion(2L, 4)
        )));
        assertThat(limiteCantidad.requiereCoordinacion()).isTrue();
        assertThat(limiteCantidad.mensaje()).isEqualTo("Para pedidos grandes, comunícate con nosotros");
        assertThat(limiteCantidad.contactoUrl()).isEqualTo("https://wa.me/51999888777");
        assertThat(limiteCantidad.cantidadTotal()).isEqualTo(10);

        // 3) Por encima de monto total aunque cantidad < 10: 9 Power = subtotal 180.00, total con IGV = 212.40 (>= 200.00)
        PedidoGrandeEvaluacionResponse encimaTotal = service.evaluar(new PedidoGrandeEvaluacionRequest(List.of(
                new DetalleEvaluacion(2L, 9)
        )));
        assertThat(encimaTotal.requiereCoordinacion()).isTrue();
        assertThat(encimaTotal.cantidadTotal()).isEqualTo(9);

        // 4) Hook de bloqueo 409 antes de reservar stock
        assertThatThrownBy(() -> service.validarParaAltaPedido(List.of(new CheckoutDTO.Linea(2L, 9))))
                .isInstanceOf(DuplicateException.class)
                .hasMessage("Para pedidos grandes, comunícate con nosotros");
    }

    @Test
    void rechazaCantidadesInvalidas400YBebidaInexistente404() {
        assertThatThrownBy(() -> service.evaluar(
                new PedidoGrandeEvaluacionRequest(List.of(new DetalleEvaluacion(1L, 0)))))
                .isInstanceOf(BadRequestException.class);

        when(bebidaRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.evaluar(
                new PedidoGrandeEvaluacionRequest(List.of(new DetalleEvaluacion(999L, 2)))))
                .isInstanceOf(NotFoundException.class);
    }
}