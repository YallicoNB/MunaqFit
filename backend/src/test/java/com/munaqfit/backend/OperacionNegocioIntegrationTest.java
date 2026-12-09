package com.munaqfit.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.munaqfit.backend.model.DetalleVenta;
import com.munaqfit.backend.model.Pago;
import com.munaqfit.backend.model.Parametro;
import com.munaqfit.backend.model.Usuario;
import com.munaqfit.backend.model.Venta;
import com.munaqfit.backend.repository.BebidaRepository;
import com.munaqfit.backend.repository.DetalleVentaRepository;
import com.munaqfit.backend.repository.PagoRepository;
import com.munaqfit.backend.repository.ParametroRepository;
import com.munaqfit.backend.repository.UsuarioRepository;
import com.munaqfit.backend.repository.VentaRepository;
import com.munaqfit.backend.security.JwtTokenProvider;
import com.munaqfit.backend.service.CajaTurnoService;
import com.munaqfit.backend.service.IgvService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "MP_TEST_DATABASE_URL", matches = ".*munaqfit_mp_sandbox_test.*")
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=${MP_TEST_DATABASE_URL}",
        "spring.jpa.show-sql=false",
        "app.checkout.mantenimiento=false",
        "app.mercadopago.public-key=APP_USR-test",
        "app.mercadopago.access-token=APP_USR-test"
})
@AutoConfigureMockMvc
@Transactional
class OperacionNegocioIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate db;
    @Autowired private JwtTokenProvider jwt;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ParametroRepository parametroRepository;
    @Autowired private BebidaRepository bebidaRepository;
    @Autowired private VentaRepository ventaRepository;
    @Autowired private DetalleVentaRepository detalleVentaRepository;
    @Autowired private PagoRepository pagoRepository;
    @Autowired private IgvService igvService;
    @Autowired private PlatformTransactionManager transactionManager;

    private String tokenAdmin;
    private String tokenEmpleado1;
    private String tokenEmpleado2;
    private Long bebidaAtomicId;

    @BeforeEach
    void preparar() {
        tokenAdmin = "Bearer " + jwt.generateToken("12345678", "ADMIN");
        tokenEmpleado1 = "Bearer " + jwt.generateToken("87654321", "EMPLEADO");
        tokenEmpleado2 = "Bearer " + jwt.generateToken("11111111", "EMPLEADO");
        bebidaAtomicId = db.queryForObject("SELECT id FROM bebida WHERE nombre = 'Atomic'", Long.class);
    }

    @Test
    void edicionUsuariosSinPasswordYValidacionesHttp() throws Exception {
        Usuario emp = usuarioRepository.findByDni("87654321").orElseThrow();
        String hashOriginal = emp.getPassword();

        // 1. Edicion sin password ni efecto de campo "rol" en el JSON -> conserva hash y rol EMPLEADO
        ObjectNode bodySinPass = json.createObjectNode();
        bodySinPass.put("nombreCompleto", "Noe Developer Editado");
        bodySinPass.put("dni", "87654321");
        bodySinPass.put("email", "noe@munaqfit.com");
        bodySinPass.put("rol", "ADMIN"); // debe ignorarse

        mvc.perform(put("/api/admin/usuarios/" + emp.getId())
                        .header("Authorization", tokenAdmin)
                        .contentType("application/json")
                        .content(bodySinPass.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreCompleto").value("Noe Developer Editado"))
                .andExpect(jsonPath("$.rol").value("EMPLEADO"));

        Usuario trasSinPass = usuarioRepository.findById(emp.getId()).orElseThrow();
        assertThat(trasSinPass.getPassword()).isEqualTo(hashOriginal);
        assertThat(trasSinPass.getRol()).isEqualTo(Usuario.Rol.EMPLEADO);

        // 2. Cambio de password valido (8-72 caracteres)
        ObjectNode bodyConPass = json.createObjectNode();
        bodyConPass.put("nombreCompleto", "Noe Developer Editado");
        bodyConPass.put("dni", "87654321");
        bodyConPass.put("email", "noe@munaqfit.com");
        bodyConPass.put("password", "ClaveNueva2026");

        mvc.perform(put("/api/admin/usuarios/" + emp.getId())
                        .header("Authorization", tokenAdmin)
                        .contentType("application/json")
                        .content(bodyConPass.toString()))
                .andExpect(status().isOk());

        assertThat(passwordEncoder.matches("ClaveNueva2026",
                usuarioRepository.findById(emp.getId()).orElseThrow().getPassword())).isTrue();

        // 3. Password corta -> 400
        bodyConPass.put("password", "123");
        mvc.perform(put("/api/admin/usuarios/" + emp.getId())
                        .header("Authorization", tokenAdmin)
                        .contentType("application/json")
                        .content(bodyConPass.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // 4. DNI duplicado con otro usuario -> 409
        ObjectNode bodyDuplicado = json.createObjectNode();
        bodyDuplicado.put("nombreCompleto", "Noe Developer");
        bodyDuplicado.put("dni", "11111111");
        bodyDuplicado.put("email", "noe@munaqfit.com");

        mvc.perform(put("/api/admin/usuarios/" + emp.getId())
                        .header("Authorization", tokenAdmin)
                        .contentType("application/json")
                        .content(bodyDuplicado.toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // 5. Usuario inexistente -> 404
        mvc.perform(put("/api/admin/usuarios/999999")
                        .header("Authorization", tokenAdmin)
                        .contentType("application/json")
                        .content(bodySinPass.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void cambioDeIgvReflejaCalculosNuevosSinAlterarVentasHistoricas() {
        Usuario emp = usuarioRepository.findByDni("87654321").orElseThrow();
        Venta historica = new Venta();
        historica.setUsuario(emp);
        historica.setNumeroPedido("PED-HIST-" + UUID.randomUUID().toString().substring(0, 8));
        historica.setSubtotal(new BigDecimal("100.00"));
        historica.setIgvTasa(new BigDecimal("0.1800"));
        historica.setIgv(new BigDecimal("18.00"));
        historica.setTotal(new BigDecimal("118.00"));
        historica.setEstado(Venta.EstadoVenta.PAGADO);
        Venta guardada = ventaRepository.saveAndFlush(historica);

        Parametro igvParam = parametroRepository.findByCodigo("IGV").orElseThrow();
        igvParam.setValor("0.10");
        parametroRepository.saveAndFlush(igvParam);

        assertThat(igvService.obtenerTasaIgv()).isEqualByComparingTo("0.10");
        assertThat(igvService.calcularTotal(new BigDecimal("100.00"))).isEqualByComparingTo("110.00");

        Venta recargada = ventaRepository.findById(guardada.getId()).orElseThrow();
        assertThat(recargada.getIgvTasa()).isEqualByComparingTo("0.1800");
        assertThat(recargada.getIgv()).isEqualByComparingTo("18.00");
        assertThat(recargada.getTotal()).isEqualByComparingTo("118.00");
    }

    @Test
    void flujoCompletoDeCajaIdempotenciaExclusionDigitalYPermisos() throws Exception {
        // Sin turno abierto devuelve 204
        mvc.perform(get("/api/empleado/caja/turnos/actual")
                        .header("Authorization", tokenEmpleado1))
                .andExpect(status().isNoContent());

        // Apertura con monto negativo devuelve 400
        ObjectNode reqNegativo = json.createObjectNode();
        reqNegativo.put("solicitudId", UUID.randomUUID().toString());
        reqNegativo.put("efectivoInicial", -10.00);
        mvc.perform(post("/api/empleado/caja/turnos")
                        .header("Authorization", tokenEmpleado1)
                        .contentType("application/json")
                        .content(reqNegativo.toString()))
                .andExpect(status().isBadRequest());

        // Apertura valida (201) + reintento idempotente (200)
        String solApertura = UUID.randomUUID().toString();
        ObjectNode reqAbrir = json.createObjectNode();
        reqAbrir.put("solicitudId", solApertura);
        reqAbrir.put("efectivoInicial", 100.00);

        JsonNode turnoAbierto = json.readTree(mvc.perform(post("/api/empleado/caja/turnos")
                        .header("Authorization", tokenEmpleado1)
                        .contentType("application/json")
                        .content(reqAbrir.toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ABIERTO"))
                .andReturn().getResponse().getContentAsString());

        long turnoId = turnoAbierto.path("id").asLong();

        mvc.perform(post("/api/empleado/caja/turnos")
                        .header("Authorization", tokenEmpleado1)
                        .contentType("application/json")
                        .content(reqAbrir.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(turnoId));

        // Segundo turno activo para el mismo empleado -> 409
        ObjectNode reqSegundo = json.createObjectNode();
        reqSegundo.put("solicitudId", UUID.randomUUID().toString());
        reqSegundo.put("efectivoInicial", 50.00);
        mvc.perform(post("/api/empleado/caja/turnos")
                        .header("Authorization", tokenEmpleado1)
                        .contentType("application/json")
                        .content(reqSegundo.toString()))
                .andExpect(status().isConflict());

        // Cobro en efectivo (18.88, paga con 50.00 -> vuelto 31.12; caja solo suma 18.88)
        ObjectNode cobroEfectivo = json.createObjectNode();
        ObjectNode ped = cobroEfectivo.putObject("pedido");
        ped.put("solicitudId", UUID.randomUUID().toString());
        ped.put("tipoVenta", "LOCAL");
        ped.put("mesa", 3);
        ped.putArray("detalles").addObject().put("bebidaId", bebidaAtomicId).put("cantidad", 1);
        cobroEfectivo.put("montoRecibido", 50.00);

        mvc.perform(post("/api/empleado/ventas/efectivo")
                        .header("Authorization", tokenEmpleado1)
                        .contentType("application/json")
                        .content(cobroEfectivo.toString()))
                .andExpect(status().isOk());

        // Registrar una venta pagada con YAPE del mismo empleado -> NO debe sumarse a ventasEfectivo
        Usuario emp1 = usuarioRepository.findByDni("87654321").orElseThrow();
        Venta ventaYape = new Venta();
        ventaYape.setUsuario(emp1);
        ventaYape.setNumeroPedido("PED-YAPE-" + UUID.randomUUID().toString().substring(0, 8));
        ventaYape.setSubtotal(new BigDecimal("20.00"));
        ventaYape.setIgvTasa(new BigDecimal("0.1800"));
        ventaYape.setIgv(new BigDecimal("3.60"));
        ventaYape.setTotal(new BigDecimal("23.60"));
        ventaYape.setEstado(Venta.EstadoVenta.PAGADO);
        ventaYape = ventaRepository.saveAndFlush(ventaYape);

        Pago pagoYape = new Pago();
        pagoYape.setVenta(ventaYape);
        pagoYape.setMontoPagado(new BigDecimal("23.60"));
        pagoYape.setMontoCambio(BigDecimal.ZERO);
        pagoYape.setTipoPago(Pago.TipoPago.YAPE);
        pagoYape.setNumeroOperacion("ORD-YAPE-99");
        pagoYape.setFechaPago(LocalDateTime.now(CajaTurnoService.ZONA_LIMA));
        pagoYape.setEstado(Pago.EstadoPago.COMPLETADO);
        pagoRepository.saveAndFlush(pagoYape);

        // Otro empleado intenta cerrar turno ajeno -> 403; turno inexistente -> 404
        ObjectNode reqCerrar = json.createObjectNode();
        reqCerrar.put("solicitudId", UUID.randomUUID().toString());
        reqCerrar.put("efectivoContado", 120.00);
        reqCerrar.put("observacion", "Cierre de prueba");

        mvc.perform(post("/api/empleado/caja/turnos/" + turnoId + "/cerrar")
                        .header("Authorization", tokenEmpleado2)
                        .contentType("application/json")
                        .content(reqCerrar.toString()))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/empleado/caja/turnos/999999/cerrar")
                        .header("Authorization", tokenEmpleado1)
                        .contentType("application/json")
                        .content(reqCerrar.toString()))
                .andExpect(status().isNotFound());

        // Cierre valido: esperado = 100.00 + 18.88 = 118.88; contado = 120.00 -> diferencia = 1.12
        mvc.perform(post("/api/empleado/caja/turnos/" + turnoId + "/cerrar")
                        .header("Authorization", tokenEmpleado1)
                        .contentType("application/json")
                        .content(reqCerrar.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CERRADO"))
                .andExpect(jsonPath("$.ventasEfectivo").value(18.88))
                .andExpect(jsonPath("$.efectivoEsperado").value(118.88))
                .andExpect(jsonPath("$.efectivoContado").value(120.00))
                .andExpect(jsonPath("$.diferencia").value(1.12));

        // Repeticion idempotente devuelve el mismo resultado
        mvc.perform(post("/api/empleado/caja/turnos/" + turnoId + "/cerrar")
                        .header("Authorization", tokenEmpleado1)
                        .contentType("application/json")
                        .content(reqCerrar.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diferencia").value(1.12));

        // Consulta ADMIN paginada (200) y bloqueo a EMPLEADO (403)
        mvc.perform(get("/api/admin/caja/turnos")
                        .param("pagina", "0")
                        .param("tamano", "20")
                        .param("usuarioId", emp1.getId().toString())
                        .header("Authorization", tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].id").value(turnoId));

        mvc.perform(get("/api/admin/caja/turnos")
                        .header("Authorization", tokenEmpleado1))
                .andExpect(status().isForbidden());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void aperturaConcurrenteDeDosHilosSoloAbreUnTurno() throws Exception {
        Usuario emp1 = usuarioRepository.findByDni("87654321").orElseThrow();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier barrera = new CyclicBarrier(2);

        Callable< Integer > intentarAbrir = () -> {
            ObjectNode req = json.createObjectNode();
            req.put("solicitudId", UUID.randomUUID().toString());
            req.put("efectivoInicial", 80.00);
            barrera.await(10, TimeUnit.SECONDS);
            MvcResult res = mvc.perform(post("/api/empleado/caja/turnos")
                            .header("Authorization", tokenEmpleado1)
                            .contentType("application/json")
                            .content(req.toString()))
                    .andReturn();
            return res.getResponse().getStatus();
        };

        try {
            var f1 = pool.submit(intentarAbrir);
            var f2 = pool.submit(intentarAbrir);
            List< Integer > statuses = List.of(f1.get(20, TimeUnit.SECONDS), f2.get(20, TimeUnit.SECONDS));

            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
            assertThat(db.queryForObject(
                    "SELECT COUNT(*) FROM caja_turno WHERE usuario_id = ? AND estado = 'ABIERTO'",
                    Integer.class, emp1.getId())).isEqualTo(1);
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
            new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                    db.update("DELETE FROM caja_turno WHERE usuario_id = ?", emp1.getId())
            );
        }
    }

    @Test
    void ticketJsonYHtmlConEscapeXssYControlDePermisos() throws Exception {
        Usuario emp1 = usuarioRepository.findByDni("87654321").orElseThrow();

        Venta venta = new Venta();
        venta.setUsuario(emp1);
        venta.setNumeroPedido("PED-TCK-" + UUID.randomUUID().toString().substring(0, 8));
        venta.setSubtotal(new BigDecimal("16.00"));
        venta.setIgvTasa(new BigDecimal("0.1800"));
        venta.setIgv(new BigDecimal("2.88"));
        venta.setTotal(new BigDecimal("18.88"));
        venta.setEstado(Venta.EstadoVenta.PENDIENTE);
        venta = ventaRepository.saveAndFlush(venta);

        DetalleVenta det = new DetalleVenta();
        det.setVenta(venta);
        det.setBebida(bebidaRepository.findById(bebidaAtomicId).orElseThrow());
        det.setCantidad(1);
        det.setPrecioUnitario(new BigDecimal("16.00"));
        det.setSubtotal(new BigDecimal("16.00"));
        detalleVentaRepository.saveAndFlush(det);

        // Venta pendiente -> 409
        mvc.perform(get("/api/empleado/ventas/" + venta.getId() + "/ticket")
                        .header("Authorization", tokenEmpleado1))
                .andExpect(status().isConflict());

        // Completar pago con caracteres potencialmente peligrosos en numeroOperacion
        venta.setEstado(Venta.EstadoVenta.PAGADO);
        ventaRepository.saveAndFlush(venta);

        Pago pago = new Pago();
        pago.setVenta(venta);
        pago.setMontoPagado(new BigDecimal("18.88"));
        pago.setMontoCambio(BigDecimal.ZERO);
        pago.setTipoPago(Pago.TipoPago.YAPE);
        pago.setNumeroOperacion("<script>alert(1)</script>");
        pago.setFechaPago(LocalDateTime.now(CajaTurnoService.ZONA_LIMA));
        pago.setEstado(Pago.EstadoPago.COMPLETADO);
        pagoRepository.saveAndFlush(pago);

        // Otro empleado -> 403
        mvc.perform(get("/api/empleado/ventas/" + venta.getId() + "/ticket")
                        .header("Authorization", tokenEmpleado2))
                .andExpect(status().isForbidden());

        // Dueno -> 200 JSON y 200 HTML escapado
        mvc.perform(get("/api/empleado/ventas/" + venta.getId() + "/ticket")
                        .header("Authorization", tokenEmpleado1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ventaId").value(venta.getId()))
                .andExpect(jsonPath("$.sandbox").value(true))
                .andExpect(jsonPath("$.total").value(18.88));

        String html = mvc.perform(get("/api/empleado/ventas/" + venta.getId() + "/ticket/imprimir")
                        .header("Authorization", tokenEmpleado1))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                .andReturn().getResponse().getContentAsString();

        assertThat(html).doesNotContain("<script>alert(1)</script>");
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(html).contains("Sandbox / demostración — ticket interno, no comprobante tributario");

        // ADMIN accede a cualquier ticket -> 200
        mvc.perform(get("/api/empleado/ventas/" + venta.getId() + "/ticket/imprimir")
                        .header("Authorization", tokenAdmin))
                .andExpect(status().isOk());
    }

    @Test
    void evaluacionPedidosGrandesHttp() throws Exception {
        // 1. Sin umbrales configurados -> desactivada
        db.update("DELETE FROM parametro WHERE codigo IN ('PEDIDO_GRANDE_CANTIDAD','PEDIDO_GRANDE_TOTAL','CONTACTO_PEDIDOS_URL')");

        ObjectNode req = json.createObjectNode();
        req.putArray("detalles").addObject().put("bebidaId", bebidaAtomicId).put("cantidad", 25);

        mvc.perform(post("/api/public/tienda/evaluacion")
                        .contentType("application/json")
                        .content(req.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiereCoordinacion").value(false))
                .andExpect(jsonPath("$.mensaje").doesNotExist())
                .andExpect(jsonPath("$.contactoUrl").doesNotExist())
                .andExpect(jsonPath("$.cantidadTotal").value(25));

        // 2. Configurando umbrales -> activa al superar cantidad o total
        Parametro pCant = new Parametro();
        pCant.setCodigo("PEDIDO_GRANDE_CANTIDAD");
        pCant.setNombre("Umbral cantidad");
        pCant.setValor("10");
        pCant.setTipoDato(Parametro.TipoDato.ENTERO);
        parametroRepository.saveAndFlush(pCant);

        Parametro pUrl = new Parametro();
        pUrl.setCodigo("CONTACTO_PEDIDOS_URL");
        pUrl.setNombre("URL contacto");
        pUrl.setValor("https://wa.me/51999888777");
        pUrl.setTipoDato(Parametro.TipoDato.TEXTO);
        parametroRepository.saveAndFlush(pUrl);

        mvc.perform(post("/api/public/tienda/evaluacion")
                        .contentType("application/json")
                        .content(req.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiereCoordinacion").value(true))
                .andExpect(jsonPath("$.mensaje").value("Para pedidos grandes, comunícate con nosotros"))
                .andExpect(jsonPath("$.contactoUrl").value("https://wa.me/51999888777"));

        // 3. Cantidad invalida -> 400
        ObjectNode reqInvalido = json.createObjectNode();
        reqInvalido.putArray("detalles").addObject().put("bebidaId", bebidaAtomicId).put("cantidad", 0);

        mvc.perform(post("/api/public/tienda/evaluacion")
                        .contentType("application/json")
                        .content(reqInvalido.toString()))
                .andExpect(status().isBadRequest());
    }
}