package com.munaqfit.backend.service;

import lombok.extern.slf4j.Slf4j;

import com.munaqfit.backend.model.DetalleVenta;
import com.munaqfit.backend.model.Bebida;
import com.munaqfit.backend.model.MovimientoInventario;
import com.munaqfit.backend.model.Producto;
import com.munaqfit.backend.model.Receta;
import com.munaqfit.backend.model.Venta;
import com.munaqfit.backend.repository.MovimientoInventarioRepository;
import com.munaqfit.backend.repository.ProductoRepository;
import com.munaqfit.backend.repository.RecetaRepository;
import com.munaqfit.backend.repository.VentaRepository;
import com.munaqfit.backend.repository.BebidaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class VentaService {

    /** Formato de fecha del numero de pedido: PED-20260928-0001 */
    private static final DateTimeFormatter FORMATO_FECHA_PEDIDO = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Autowired
    private VentaRepository ventaRepository;

    @Autowired
    private BebidaRepository bebidaRepository;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private RecetaRepository recetaRepository;

    @Autowired
    private MovimientoInventarioRepository movimientoRepository;

    @Autowired
    private AlertaSseService alertaSseService;
    @Autowired private PedidoGrandeService pedidosGrandes;
    @Autowired private IgvService igvService;
    @Autowired private BeneficiosService beneficios;

    /**
     * Registra una venta completa: calcula el IGV y el total, guarda los
     * detalles, descuenta el stock de los insumos segun la receta de cada
     * bebida y deja el movimiento registrado en el kardex.
     */
    @Transactional
    public Venta procesarVenta(Venta venta, List<DetalleVenta> detalles) {

        if (venta == null) {
            throw new IllegalArgumentException("No se envio la informacion de la venta");
        }
        if (detalles == null || detalles.isEmpty()) {
            throw new IllegalArgumentException("La venta debe tener al menos un producto");
        }
        // El usuario lo resuelve el controller a partir del token JWT
        if (venta.getOrigen()!=Venta.Origen.WEB && (venta.getUsuario() == null || venta.getUsuario().getId() == null)) {
            throw new IllegalArgumentException("No se pudo determinar el empleado que registra la venta");
        }

        // ---- 1. Calcular el subtotal de cada detalle ----
        BigDecimal subtotal = BigDecimal.ZERO;
        for (DetalleVenta detalle : detalles) {

            if (detalle.getBebida() == null || detalle.getBebida().getId() == null) {
                throw new IllegalArgumentException("Cada detalle debe referenciar una bebida existente");
            }
            if (detalle.getCantidad() == null || detalle.getCantidad() <= 0) {
                throw new IllegalArgumentException("La cantidad de cada producto debe ser mayor a cero");
            }

            // El precio SIEMPRE sale del catalogo: el frontend solo manda el
            // id de la bebida. Asi un cliente no puede alterar el precio.
            Bebida bebida = bebidaRepository.findById(detalle.getBebida().getId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Bebida no encontrada con id " + detalle.getBebida().getId()));
            detalle.setBebida(bebida);
            if(!Boolean.TRUE.equals(bebida.getActivo())) throw new IllegalArgumentException("La bebida ya no esta disponible.");

            BigDecimal precioUnitario = bebida.getPrecio();

            detalle.setPrecioUnitario(precioUnitario);
            detalle.setSubtotal(precioUnitario.multiply(BigDecimal.valueOf(detalle.getCantidad())));
            subtotal = subtotal.add(detalle.getSubtotal());
        }

        // ---- 2. Calcular IGV y total ----
        pedidosGrandes.validarParaAltaPedido(detalles.stream().map(d ->
                new com.munaqfit.backend.dto.CheckoutDTO.Linea(d.getBebida().getId(),d.getCantidad())).toList());
        // La tasa sale de la tabla parametro: antes estaba fija en el codigo
        // y cambiarla exigia recompilar y volver a desplegar.
        BigDecimal igvTasa = igvService.obtenerTasaIgv();
        BigDecimal subtotalRedondeado = subtotal.setScale(2, RoundingMode.HALF_UP);
        var oferta = beneficios.bloquearYSeleccionar(venta);
        BigDecimal descuento=beneficios.descuento(subtotalRedondeado,oferta);
        venta.setDescuento(descuento);
        venta.setBeneficioCodigo(oferta==null?null:oferta.codigo());
        subtotalRedondeado=subtotalRedondeado.subtract(descuento);
        BigDecimal igv = subtotalRedondeado.multiply(igvTasa).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotalRedondeado.add(igv).setScale(2, RoundingMode.HALF_UP);

        venta.setSubtotal(subtotalRedondeado);
        venta.setIgvTasa(igvTasa);
        venta.setIgv(igv);
        venta.setTotal(total);
        venta.setEstado(Venta.EstadoVenta.PENDIENTE);
        venta.setEstadoPreparacion(Venta.EstadoPreparacion.NO_INICIADO);
        venta.setListoEstimadoEn(null);
        venta.setFechaHora(LocalDateTime.now());
        if (venta.getNumeroPedido() == null || venta.getNumeroPedido().isBlank()) {
            venta.setNumeroPedido(generarNumeroPedido());
        }

        // ---- 3. Guardar la venta con sus detalles ----
        venta.getDetalles().clear();
        for (DetalleVenta detalle : detalles) {
            detalle.setVenta(venta);
            venta.getDetalles().add(detalle);
        }
        Venta guardada = ventaRepository.save(venta);
        beneficios.reservar(guardada,oferta);

        // ---- 4. Descontar stock de los insumos y registrar en el kardex ----
        descontarInventario(guardada, detalles);

        Venta confirmada = ventaRepository.save(guardada);
        log.info("Venta {} registrada por {} por S/ {}", confirmada.getNumeroPedido(),
                confirmada.getUsuario()==null?"WEB":confirmada.getUsuario().getId(), confirmada.getTotal());
        return confirmada;
    }

    /**
     * Recorre las recetas de cada bebida vendida y descuenta el stock de los
     * insumos. Si un mismo insumo aparece en varias bebidas de la misma venta
     * se acumula el descuento para generar un solo movimiento.
     */
    private void descontarInventario(Venta venta, List<DetalleVenta> detalles) {

        Map<Long, BigDecimal> descuentoPorProducto = new LinkedHashMap<>();
        Map<Long, Producto> productos = new LinkedHashMap<>();

        for (DetalleVenta detalle : detalles) {
            List<Receta> recetas = recetaRepository.findByBebidaId(detalle.getBebida().getId());

            for (Receta receta : recetas) {
                Producto producto = receta.getProducto();
                if (producto == null || producto.getId() == null) {
                    continue;
                }

                // La cantidad de la receta ya esta en la unidad del producto
                // (producto.unidad_medida), asi que no hay nada que convertir:
                // multiplicar por cuantos vasos de esa bebida se vendieron.
                BigDecimal aDescontar = receta.getCantidad()
                        .multiply(BigDecimal.valueOf(detalle.getCantidad()));

                descuentoPorProducto.merge(producto.getId(), aDescontar, BigDecimal::add);
                productos.put(producto.getId(), producto);
            }
        }

        for (Map.Entry<Long, BigDecimal> entry : descuentoPorProducto.entrySet()) {

            Producto producto = productos.get(entry.getKey());
            BigDecimal aDescontar = entry.getValue();

            BigDecimal stockAnterior = producto.getStockActual() != null
                    ? producto.getStockActual()
                    : BigDecimal.ZERO;
            BigDecimal stockNuevo = stockAnterior.subtract(aDescontar);

            // No dejamos que el stock quede en negativo
            if (stockNuevo.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalStateException(
                        "Stock insuficiente de '" + producto.getNombre() + "'. Disponible: "
                                + stockAnterior.stripTrailingZeros().toPlainString()
                                + ", requerido: " + aDescontar.stripTrailingZeros().toPlainString());
            }

            MovimientoInventario movimiento = new MovimientoInventario();
            movimiento.setProducto(producto);
            movimiento.setTipoMovimiento(MovimientoInventario.TipoMovimiento.SALIDA);
            movimiento.setCantidad(aDescontar);
            movimiento.setStockAnterior(stockAnterior);
            movimiento.setStockNuevo(stockNuevo);
            movimiento.setMotivo("Venta " + venta.getNumeroPedido());
            movimiento.setTipoReferencia(MovimientoInventario.TipoReferencia.VENTA);
            movimiento.setReferenciaId(venta.getId());
            movimiento.setFechaMovimiento(LocalDateTime.now());
            movimiento.setUsuario(venta.getUsuario());
            movimientoRepository.save(movimiento);

            producto.setStockActual(stockNuevo);
            productoRepository.save(producto);

            // REQ-021 (reparto 3, P1): si este descuento dejo el insumo en o
            // por debajo del stock critico, se avisa en tiempo real por SSE.
            // El aviso sale despues del commit: si la transaccion revienta,
            // no queremos una alerta de un descuento que nunca ocurrio.
            if (producto.getStockCritico() != null
                    && stockNuevo.compareTo(producto.getStockCritico()) <= 0) {
                Producto productoCritico = producto;
                BigDecimal stockFinal = stockNuevo;
                alertaSseService.notificarTrasCommit(
                        () -> alertaSseService.notificarStockCritico(productoCritico, stockFinal));
            }
        }
    }

    /**
     * Numero de pedido legible para el cliente: PED-YYYYMMDD-####.
     * La secuencia se reinicia cada dia y se deriva del ultimo pedido
     * emitido hoy (la columna es UNIQUE: si dos empleados chocan en el
     * mismo instante, el segundo transaccion falla y se reintenta).
     */
    private String generarNumeroPedido() {
        String prefijo = "PED-" + LocalDate.now().format(FORMATO_FECHA_PEDIDO) + "-";
        List<String> ultimos = ventaRepository.findUltimosNumeroPedido(prefijo + "%", PageRequest.of(0, 1));
        String ultimoDeHoy = ultimos.isEmpty() ? null : ultimos.get(0);

        int secuencia = 1;
        if (ultimoDeHoy != null && ultimoDeHoy.length() > prefijo.length()) {
            try {
                secuencia = Integer.parseInt(ultimoDeHoy.substring(prefijo.length())) + 1;
            } catch (NumberFormatException ignorado) {
                // El ultimo pedido no termina en numeros: se reinicia en 1.
            }
        }
        return String.format("%s%04d", prefijo, secuencia);
    }
}
