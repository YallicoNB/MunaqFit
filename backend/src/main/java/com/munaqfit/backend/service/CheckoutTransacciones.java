package com.munaqfit.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.munaqfit.backend.config.MercadoPagoConfig;
import com.munaqfit.backend.dto.*;
import com.munaqfit.backend.exception.CustomExceptions.*;
import com.munaqfit.backend.model.*;
import com.munaqfit.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.LocalDateTime;
import java.util.*;

/** Transacciones cortas y durables, separadas de las llamadas HTTP al proveedor. */
@Service
public class CheckoutTransacciones {
    private final SesionPagoRepository sesiones;
    private final IntentoPagoRepository intentos;
    private final UsuarioRepository usuarios;
    private final VentaService ventas;
    private final PagoService pagos;
    private final MercadoPagoConfig config;
    private final ObjectMapper json;
    private final MovimientoInventarioRepository movimientos;
    private final ProductoRepository productos;
    @org.springframework.beans.factory.annotation.Autowired private TiendaService tienda;
    @org.springframework.beans.factory.annotation.Autowired private ClienteCuentaService clientes;
    @org.springframework.beans.factory.annotation.Autowired private TerminosService terminos;
    @org.springframework.beans.factory.annotation.Autowired private BeneficiosService beneficios;
    @org.springframework.beans.factory.annotation.Autowired private PedidoGrandeService pedidosGrandes;
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entities;

    private void recargarEstadoTransaccional() {
        // OpenEntityManagerInView conserva entidades leidas antes de la llamada HTTP al proveedor.
        // El bloqueo debe consultar datos actuales, no esa copia anterior a otra confirmacion.
        entities.flush();
        entities.clear();
    }

    public CheckoutTransacciones(SesionPagoRepository sesiones, IntentoPagoRepository intentos,
            UsuarioRepository usuarios, VentaService ventas, PagoService pagos, MercadoPagoConfig config, ObjectMapper json,
            MovimientoInventarioRepository movimientos, ProductoRepository productos) {
        this.sesiones=sesiones; this.intentos=intentos; this.usuarios=usuarios; this.ventas=ventas;
        this.pagos=pagos; this.config=config; this.json=json;
        this.movimientos=movimientos; this.productos=productos;
    }

    @Transactional
    public CheckoutDTO.Sesion crear(CheckoutDTO.Crear request, String dni) {
        recargarEstadoTransaccional();
        config.exigirConfiguracion();
        String huella = sha256(serializar(request));
        SesionPago existente = sesiones.findBySolicitudId(request.solicitudId()).orElse(null);
        if (existente != null) {
            autorizar(existente, dni);
            if (!existente.getHuellaSolicitud().equals(huella)) throw new DuplicateException("Esta solicitud ya pertenece a otro pedido.");
            return vista(existente);
        }
        Usuario usuario = usuarios.findByDni(dni).orElseThrow(() -> new UnauthorizedException("Sesion no valida"));
        Venta venta = new Venta();
        venta.setUsuario(usuario); venta.setMesa(request.mesa());
        venta.setTipoVenta(Venta.TipoVenta.valueOf(request.tipoVenta())); venta.setNotas(request.notas());
        venta.setPreparacionMinutos(tienda.configuracion().preparacionMinutos());
        List<DetalleVenta> detalles = request.detalles().stream().map(linea -> {
            DetalleVenta d = new DetalleVenta(); Bebida b = new Bebida(); b.setId(linea.bebidaId());
            d.setBebida(b); d.setCantidad(linea.cantidad()); return d;
        }).toList();
        Venta guardada = ventas.procesarVenta(venta, detalles);
        SesionPago sesion = new SesionPago();
        byte[] random = new byte[32]; new SecureRandom().nextBytes(random);
        sesion.setToken(HexFormat.of().formatHex(random)); sesion.setSolicitudId(request.solicitudId());
        sesion.setHuellaSolicitud(huella); sesion.setVenta(guardada); sesion.setCreadaEn(LocalDateTime.now());
        sesion.setExpiraEn(LocalDateTime.now().plusMinutes(config.getSessionMinutes()));
        sesiones.saveAndFlush(sesion);
        return vista(sesion);
    }

    @Transactional
    public CheckoutDTO.Sesion crearWeb(TiendaDTO.Pedido request,String sujeto) {
        recargarEstadoTransaccional();config.exigirConfiguracion();
        String huella=sha256(serializar(request));
        SesionPago existente=sesiones.findBySolicitudId(request.solicitudId()).orElse(null);
        if(existente!=null) {
            if(existente.getVenta().getOrigen()!=Venta.Origen.WEB||!existente.getHuellaSolicitud().equals(huella))
                throw new DuplicateException("La solicitud ya fue utilizada para otro pedido.");
            var cuenta=existente.getVenta().getClienteCuenta();
            if(cuenta!=null&&(sujeto==null||!sujeto.equals("cliente:"+cuenta.getId()))) throw new ForbiddenException("El pedido pertenece a otra cuenta.");
            return vista(existente);
        }
        var versionAceptada=terminos.validar(request);
        pedidosGrandes.validarParaAltaPedido(request.detalles());
        for(var linea:request.detalles())if(tienda.disponibles(linea.bebidaId())<linea.cantidad())
            throw new BadRequestException("Una bebida no tiene disponibilidad suficiente. Actualiza el catalogo.");
        Venta venta=new Venta();venta.setOrigen(Venta.Origen.WEB);venta.setTipoVenta(Venta.TipoVenta.RECOJO);
        venta.setContactoNombre(request.nombre().trim());venta.setContactoCelular(request.celular());
        venta.setContactoEmail(request.email()==null||request.email().isBlank()?null:request.email().trim());
        venta.setNotas(request.notas());venta.setPreparacionMinutos(tienda.configuracion().preparacionMinutos());
        if(sujeto!=null)venta.setClienteCuenta(clientes.buscar(sujeto));
        List<DetalleVenta> detalles=request.detalles().stream().map(l->{var d=new DetalleVenta();var b=new Bebida();
            b.setId(l.bebidaId());d.setBebida(b);d.setCantidad(l.cantidad());return d;}).toList();
        Venta guardada=ventas.procesarVenta(venta,detalles);
        terminos.guardar(guardada,versionAceptada);
        SesionPago s=new SesionPago();byte[] random=new byte[32];new SecureRandom().nextBytes(random);
        s.setToken(HexFormat.of().formatHex(random));s.setSolicitudId(request.solicitudId());s.setHuellaSolicitud(huella);
        s.setVenta(guardada);s.setCreadaEn(LocalDateTime.now());s.setExpiraEn(LocalDateTime.now().plusMinutes(Math.min(config.getSessionMinutes(),20)));
        sesiones.saveAndFlush(s);return vista(s);
    }

    @Transactional(readOnly = true)
    public CheckoutDTO.Sesion consultar(String token) { return vista(buscar(token)); }

    @Transactional(readOnly = true)
    public CheckoutDTO.Sesion consultarCaja(Long id, String dni) {
        SesionPago s = sesiones.findById(id).orElseThrow(() -> new NotFoundException("Sesion no encontrada"));
        autorizar(s, dni); return vista(s);
    }

    @Transactional
    public CheckoutDTO.Sesion renovar(Long id, String dni) {
        recargarEstadoTransaccional();
        SesionPago s = sesiones.bloquearPorId(id).orElseThrow(() -> new NotFoundException("Sesion no encontrada"));
        autorizar(s,dni);
        if (s.getVenta().getEstado()!=Venta.EstadoVenta.PENDIENTE) throw new DuplicateException("El pedido no admite nuevos pagos.");
        IntentoPago ultimo=intentos.findFirstBySesionIdOrderByIdDesc(id).orElse(null);
        if (ultimo!=null && !terminal(ultimo)) throw new DuplicateException("Primero confirma el resultado del intento pendiente.");
        byte[] random=new byte[32]; new SecureRandom().nextBytes(random);
        s.setToken(HexFormat.of().formatHex(random)); s.setExpiraEn(LocalDateTime.now().plusMinutes(config.getSessionMinutes()));
        return vista(s);
    }

    @Transactional
    public CheckoutDTO.Sesion cancelar(Long id, String dni) {
        recargarEstadoTransaccional();
        SesionPago s=sesiones.bloquearPorId(id).orElseThrow(() -> new NotFoundException("Sesion no encontrada"));
        autorizar(s,dni);
        return cancelarInterno(s,usuarios.findByDni(dni).orElseThrow());
    }
    @Transactional public void vencer(Long id) {
        recargarEstadoTransaccional();var s=sesiones.bloquearPorId(id).orElseThrow();
        if(s.getVenta().getOrigen()!=Venta.Origen.WEB||s.getExpiraEn().isAfter(LocalDateTime.now())
                ||s.getVenta().getEstado()!=Venta.EstadoVenta.PENDIENTE)return;
        IntentoPago ultimo=intentos.findFirstBySesionIdOrderByIdDesc(id).orElse(null);
        if(ultimo==null||terminal(ultimo))cancelarInterno(s,null);
    }
    private CheckoutDTO.Sesion cancelarInterno(SesionPago s,Usuario operador) {
        Long id=s.getId();Venta venta=s.getVenta();
        if(venta.getEstado()==Venta.EstadoVenta.CANCELADO) return vista(s);
        if(venta.getEstado()!=Venta.EstadoVenta.PENDIENTE) throw new DuplicateException("No se puede cancelar una venta pagada.");
        IntentoPago ultimo=intentos.findFirstBySesionIdOrderByIdDesc(id).orElse(null);
        if(ultimo!=null && !terminal(ultimo)) throw new DuplicateException("Hay un resultado de pago pendiente. Confirma ese intento antes de cancelar.");
        // Revertir las cantidades originales del kardex, no recetas que pudieron cambiar despues.
        for(MovimientoInventario salida:movimientos.findByTipoReferenciaAndReferenciaIdAndTipoMovimiento(
                MovimientoInventario.TipoReferencia.VENTA,venta.getId(),MovimientoInventario.TipoMovimiento.SALIDA)) {
            Producto p=salida.getProducto();
            MovimientoInventario ingreso=new MovimientoInventario(); ingreso.setProducto(p);
            ingreso.setTipoMovimiento(MovimientoInventario.TipoMovimiento.INGRESO); ingreso.setCantidad(salida.getCantidad());
            ingreso.setStockAnterior(p.getStockActual()); ingreso.setStockNuevo(p.getStockActual().add(salida.getCantidad()));
            ingreso.setUsuario(operador); ingreso.setFechaMovimiento(LocalDateTime.now());
            ingreso.setMotivo("Cancelacion sandbox "+venta.getNumeroPedido());
            ingreso.setTipoReferencia(MovimientoInventario.TipoReferencia.VENTA); ingreso.setReferenciaId(venta.getId());
            movimientos.save(ingreso); p.setStockActual(ingreso.getStockNuevo()); productos.save(p);
        }
        venta.setEstado(Venta.EstadoVenta.CANCELADO);
        beneficios.liberar(venta.getId());
        return vista(s);
    }

    @Transactional(readOnly=true) public CheckoutDTO.Operacion porOrder(JsonNode order) {
        String referencia=order.path("external_reference").asText();
        if(!referencia.startsWith("MF-SANDBOX-"))return null;
        var s=sesiones.findBySolicitudId(referencia.substring(11)).orElse(null);if(s==null)return null;
        IntentoPago i=intentos.findByProveedorId(order.path("id").asText()).orElseGet(()->intentos.findFirstBySesionIdOrderByIdDesc(s.getId()).filter(p->!terminal(p)).orElse(null));
        return i==null||!i.getSesion().getId().equals(s.getId())?null:operacion(i);
    }
    @Transactional(readOnly=true) public java.util.List<CheckoutDTO.Sesion> pedidosCliente(String sujeto) {
        Long id=clientes.buscar(sujeto).getId();
        // Solo el titular recibe el enlace con capacidad de seguimiento de sus pedidos.
        return entities.createQuery("select s from SesionPago s where s.venta.clienteCuenta.id=:id order by s.id desc",SesionPago.class)
                .setParameter("id",id).setMaxResults(50).getResultList().stream().map(this::vista).toList();
    }

    @Transactional(readOnly=true)
    public CheckoutDTO.Operacion pendienteCaja(Long id, String dni) {
        SesionPago s=sesiones.findById(id).orElseThrow(() -> new NotFoundException("Sesion no encontrada"));
        autorizar(s,dni);
        return intentos.findFirstBySesionIdOrderByIdDesc(id).filter(i -> !terminal(i)).map(this::operacion).orElse(null);
    }

    @Transactional
    public CheckoutDTO.Operacion preparar(String token, CheckoutDTO.Pagar datos) {
        recargarEstadoTransaccional();
        SesionPago s = sesiones.bloquearPorToken(token).orElseThrow(() -> new NotFoundException("Enlace no valido"));
        if (s.getVenta().getEstado() != Venta.EstadoVenta.PENDIENTE) throw new DuplicateException("El pedido ya fue pagado o cancelado.");
        if (s.getExpiraEn().isBefore(LocalDateTime.now())) throw new BadRequestException("El enlace de pago ha vencido. Consulta con caja.");
        IntentoPago existente = intentos.findByIdempotencyKey(datos.intentoId()).orElse(null);
        if (existente != null) {
            if (!existente.getSesion().getId().equals(s.getId())) throw new DuplicateException("El intento pertenece a otra sesion.");
            return operacion(existente);
        }
        IntentoPago ultimo = intentos.findFirstBySesionIdOrderByIdDesc(s.getId()).orElse(null);
        if (ultimo != null && !terminal(ultimo)) return operacion(ultimo);
        IntentoPago intento = new IntentoPago();
        intento.setSesion(s); intento.setMetodo(datos.metodo()); intento.setIdempotencyKey(datos.intentoId());
        intento.setEstado(IntentoPago.Estado.PROCESANDO); intento.setCreadoEn(LocalDateTime.now());
        intento.setMensaje("Consultando el resultado en Mercado Pago Sandbox.");
        Map<String,Object> metodo = new LinkedHashMap<>();
        metodo.put("id", "YAPE".equals(datos.metodo()) ? "yape" : datos.paymentMethodId());
        metodo.put("type", "YAPE".equals(datos.metodo()) ? "debit_card" : datos.paymentTypeId());
        metodo.put("token", datos.token());
        if ("TARJETA".equals(datos.metodo())) metodo.put("installments", datos.cuotas() == null ? 1 : datos.cuotas());
        Map<String,Object> payer = new LinkedHashMap<>(); payer.put("email", datos.email());
        payer.put("entity_type", "individual");
        if ("YAPE".equals(datos.metodo())) payer.put("phone", Map.of("area_code","51", "number",datos.celular()));
        if (datos.documentoTipo()!=null && datos.documentoNumero()!=null)
            payer.put("identification", Map.of("type",datos.documentoTipo(),"number",datos.documentoNumero()));
        String total = s.getVenta().getTotal().setScale(2).toPlainString();
        intento.setSolicitudProveedor(serializar(Map.of("type","online", "processing_mode","automatic",
                "external_reference", referencia(s), "total_amount",total, "payer",payer,
                "transactions",Map.of("payments",List.of(Map.of("amount",total,"payment_method",metodo))))));
        intentos.saveAndFlush(intento); return operacion(intento);
    }

    @Transactional(readOnly = true)
    public CheckoutDTO.Operacion pendiente(String token) {
        SesionPago s = buscar(token);
        return intentos.findFirstBySesionIdOrderByIdDesc(s.getId()).filter(i -> !terminal(i)).map(this::operacion).orElse(null);
    }
    @Transactional(readOnly=true) public CheckoutDTO.Operacion intento(Long id){return intentos.findById(id).filter(i->!terminal(i)).map(this::operacion).orElse(null);}

    @Transactional
    public void aplicar(CheckoutDTO.Operacion op, JsonNode order, String rechazo) {
        recargarEstadoTransaccional();
        SesionPago s = sesiones.bloquearPorId(op.sesionId()).orElseThrow();
        IntentoPago intento = intentos.findById(op.intentoDbId()).orElseThrow();
        if (terminal(intento)) return;
        if (rechazo != null) {
            intento.setEstado(IntentoPago.Estado.RECHAZADO); intento.setMensaje(rechazo); intento.setSolicitudProveedor(null); return;
        }
        if (order == null || !order.path("id").asText().startsWith("ORD")) return;
        intento.setProveedorId(order.path("id").asText());
        if (MercadoPagoGateway.aprobada(order, s.getVenta().getTotal(), referencia(s), intento.getMetodo())) {
            if (s.getVenta().getEstado() != Venta.EstadoVenta.PENDIENTE) {
                intento.setMensaje("Pago recibido; el estado del pedido requiere revision de caja."); return;
            }
            PagoRequest pago = new PagoRequest(); pago.setVentaId(s.getVenta().getId());
            pago.setMontoPagado(s.getVenta().getTotal()); pago.setTipoPago(intento.getMetodo());
            pago.setNumeroOperacion(intento.getProveedorId()); pago.setBanco("Mercado Pago Sandbox");
            pagos.registrarPago(pago);
            intento.setEstado(IntentoPago.Estado.APROBADO); intento.setMensaje("Pago de prueba aprobado. No se movio dinero real.");
            intento.setSolicitudProveedor(null);
        } else if (Set.of("failed","canceled","cancelled","expired").contains(order.path("status").asText())) {
            intento.setEstado(IntentoPago.Estado.RECHAZADO); intento.setMensaje("Pago de prueba rechazado o cancelado. Puedes volver a intentar.");
            intento.setSolicitudProveedor(null);
        } else {
            intento.setEstado(IntentoPago.Estado.PENDIENTE);
            intento.setMensaje("Pendiente de confirmacion del proveedor. No vuelvas a pagar; comprobaremos este intento.");
        }
    }

    private SesionPago buscar(String token) {
        if (token == null || !token.matches("[a-f0-9]{64}")) throw new NotFoundException("Enlace no valido");
        return sesiones.findByToken(token).orElseThrow(() -> new NotFoundException("Enlace no valido"));
    }
    private void autorizar(SesionPago s, String dni) {
        Usuario u = usuarios.findByDni(dni).orElseThrow(() -> new UnauthorizedException("Sesion no valida"));
        if (u.getRol()!=Usuario.Rol.ADMIN && s.getVenta().getOrigen()!=Venta.Origen.WEB
                && (s.getVenta().getUsuario()==null || !s.getVenta().getUsuario().getId().equals(u.getId())))
            throw new ForbiddenException("No puedes consultar el cobro de otro empleado.");
    }
    private CheckoutDTO.Sesion vista(SesionPago s) {
        Venta v = s.getVenta();
        CheckoutDTO.Intento intento = intentos.findFirstBySesionIdOrderByIdDesc(s.getId())
                .map(i -> new CheckoutDTO.Intento(i.getIdempotencyKey(), i.getEstado().name(), i.getMensaje(), i.getProveedorId())).orElse(null);
        return new CheckoutDTO.Sesion(s.getId(), v.getId(), v.getNumeroPedido(), v.getEstado().name(), v.getTotal(),s.getExpiraEn(),
                s.getExpiraEn().isBefore(LocalDateTime.now()), config.getFrontendUrl().replaceAll("/$","")+"/pagar/"+s.getToken(),
                config.getPublicKey(), true, v.getDetalles().stream().map(d -> new CheckoutDTO.Item(d.getBebida().getNombre(),d.getCantidad(),d.getSubtotal())).toList(), intento,
                v.getTipoVenta().name(),v.getOrigen().name(),v.getEstadoPreparacion().name(),v.getPreparacionMinutos(),v.getListoEstimadoEn(),v.getDescuento(),v.getBeneficioCodigo());
    }
    private boolean terminal(IntentoPago i) { return Set.of(IntentoPago.Estado.APROBADO,IntentoPago.Estado.RECHAZADO,IntentoPago.Estado.ERROR).contains(i.getEstado()); }
    private CheckoutDTO.Operacion operacion(IntentoPago i) { return new CheckoutDTO.Operacion(i.getSesion().getId(),i.getId(),i.getIdempotencyKey(),i.getProveedorId(),i.getSolicitudProveedor(),i.getEstado().name()); }
    private String referencia(SesionPago s) { return "MF-SANDBOX-"+s.getSolicitudId(); }
    private String serializar(Object value) {
        try { return json.writeValueAsString(value); } catch (Exception e) { throw new IllegalArgumentException("Datos de pago invalidos"); }
    }
    private String sha256(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
