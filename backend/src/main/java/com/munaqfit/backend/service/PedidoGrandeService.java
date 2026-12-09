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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PedidoGrandeService {

    public static final String PARAM_CANTIDAD = "PEDIDO_GRANDE_CANTIDAD";
    public static final String PARAM_TOTAL = "PEDIDO_GRANDE_TOTAL";
    public static final String PARAM_CONTACTO_URL = "CONTACTO_PEDIDOS_URL";
    public static final String MENSAJE_COORDINACION = "Para pedidos grandes, comunícate con nosotros";

    private final BebidaRepository bebidaRepository;
    private final ParametroRepository parametroRepository;
    private final IgvService igvService;

    @Transactional(readOnly = true)
    public PedidoGrandeEvaluacionResponse evaluar(PedidoGrandeEvaluacionRequest request) {
        if (request == null || request.detalles() == null || request.detalles().isEmpty()) {
            throw new BadRequestException("El pedido debe incluir al menos un detalle");
        }
        return evaluarDetalles(request.detalles());
    }

    /**
     * Hook de validacion para que el Integrante 1 lo conecte al alta del pedido
     * (antes de reservar stock). Si el pedido requiere coordinacion, lanza
     * DuplicateException (HTTP 409) con el formato comun {timestamp, status, message}.
     */
    @Transactional(readOnly = true)
    public void validarParaAltaPedido(List< CheckoutDTO.Linea > lineas) {
        if (lineas == null || lineas.isEmpty()) {
            return;
        }
        List< DetalleEvaluacion > detalles = lineas.stream()
                .map(l -> new DetalleEvaluacion(l.bebidaId(), l.cantidad()))
                .toList();
        PedidoGrandeEvaluacionResponse resultado = evaluarDetalles(detalles);
        if (resultado.requiereCoordinacion()) {
            throw new DuplicateException(resultado.mensaje());
        }
    }

    private PedidoGrandeEvaluacionResponse evaluarDetalles(List< DetalleEvaluacion > detalles) {
        int cantidadTotal = 0;
        BigDecimal subtotal = BigDecimal.ZERO;

        for (DetalleEvaluacion linea : detalles) {
            if (linea == null || linea.bebidaId() == null || linea.bebidaId() <= 0) {
                throw new BadRequestException("Cada detalle debe referenciar una bebida valida");
            }
            if (linea.cantidad() == null || linea.cantidad() <= 0) {
                throw new BadRequestException("La cantidad de cada producto debe ser mayor a cero");
            }

            Bebida bebida = bebidaRepository.findById(linea.bebidaId())
                    .orElseThrow(() -> new NotFoundException("Bebida no encontrada con id " + linea.bebidaId()));

            if (!Boolean.TRUE.equals(bebida.getActivo())) {
                throw new BadRequestException("La bebida '" + bebida.getNombre() + "' no esta disponible.");
            }

            cantidadTotal = Math.addExact(cantidadTotal, linea.cantidad());
            BigDecimal precioServidor = bebida.getPrecio() != null ? bebida.getPrecio() : BigDecimal.ZERO;
            subtotal = subtotal.add(precioServidor.multiply(BigDecimal.valueOf(linea.cantidad())));
        }

        Optional< Integer > umbralCantidad = leerUmbralEntero(PARAM_CANTIDAD);
        Optional< BigDecimal > umbralTotal = leerUmbralDecimal(PARAM_TOTAL);

        // Sin umbrales configurados, la regla queda desactivada
        if (umbralCantidad.isEmpty() && umbralTotal.isEmpty()) {
            return new PedidoGrandeEvaluacionResponse(false, null, null, cantidadTotal);
        }

        BigDecimal totalConIgv = igvService.calcularTotal(subtotal.setScale(2, RoundingMode.HALF_UP));

        boolean superaCantidad = umbralCantidad.isPresent() && cantidadTotal >= umbralCantidad.get();
        boolean superaTotal = umbralTotal.isPresent() && totalConIgv.compareTo(umbralTotal.get()) >= 0;

        if (!superaCantidad && !superaTotal) {
            return new PedidoGrandeEvaluacionResponse(false, null, null, cantidadTotal);
        }

        String contactoUrl = parametroRepository.findByCodigo(PARAM_CONTACTO_URL)
                .map(Parametro::getValor)
                .map(String::trim)
                .filter(v -> !v.isEmpty())
                .orElse(null);

        return new PedidoGrandeEvaluacionResponse(true, MENSAJE_COORDINACION, contactoUrl, cantidadTotal);
    }

    private Optional< Integer > leerUmbralEntero(String codigo) {
        return parametroRepository.findByCodigo(codigo)
                .map(Parametro::getValor)
                .map(String::trim)
                .filter(v -> !v.isEmpty())
                .flatMap(v -> {
                    try {
                        int parsed = Integer.parseInt(v);
                        return parsed > 0 ? Optional.of(parsed) : Optional.empty();
                    } catch (NumberFormatException ex) {
                        return Optional.empty();
                    }
                });
    }

    private Optional< BigDecimal > leerUmbralDecimal(String codigo) {
        return parametroRepository.findByCodigo(codigo)
                .map(Parametro::getValor)
                .map(String::trim)
                .filter(v -> !v.isEmpty())
                .flatMap(v -> {
                    try {
                        BigDecimal parsed = new BigDecimal(v);
                        return parsed.compareTo(BigDecimal.ZERO) > 0 ? Optional.of(parsed) : Optional.empty();
                    } catch (NumberFormatException ex) {
                        return Optional.empty();
                    }
                });
    }
}