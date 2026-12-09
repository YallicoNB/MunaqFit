package com.munaqfit.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.munaqfit.backend.security.JwtTokenProvider;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** API, autorizacion y persistencia reales. Cada escenario se revierte en MySQL aislado. */
@EnabledIfEnvironmentVariable(named="MP_TEST_DATABASE_URL",matches=".*munaqfit_mp_sandbox_test.*")
@SpringBootTest(properties={"spring.config.import=", "spring.datasource.url=${MP_TEST_DATABASE_URL}",
    "spring.jpa.show-sql=false", "app.checkout.mantenimiento=false"})
@AutoConfigureMockMvc @Transactional
class AdministracionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired EntityManager em;
    @Autowired JwtTokenProvider jwt;
    @Autowired PasswordEncoder encoder;
    String admin,empleado; long bebida,producto,categoria,proveedor;
    @BeforeEach void preparar(){
        admin="Bearer "+jwt.generateToken("12345678","ADMIN");
        empleado="Bearer "+jwt.generateToken("87654321","EMPLEADO");
        bebida=db.queryForObject("SELECT id FROM bebida WHERE nombre='Atomic'",Long.class);
        producto=db.queryForObject("SELECT id FROM producto WHERE nombre='Naranja'",Long.class);
        categoria=db.queryForObject("SELECT categoria_id FROM producto WHERE id=?",Long.class,producto);
        proveedor=db.queryForObject("SELECT MIN(id) FROM proveedor",Long.class);
    }
    JsonNode crearProveedor()throws Exception{
        return json.readTree(mvc.perform(post("/api/admin/proveedores").header("Authorization",admin)
            .contentType("application/json").content("{\"nombre\":\"  Proveedor QA  \",\"ruc\":\"20123456789\",\"telefono\":\"999888777\",\"direccion\":\"Local QA\",\"contactoNombre\":\"Contacto QA\",\"tipoContrato\":\"FIJO\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Proveedor QA")).andReturn().getResponse().getContentAsString());
    }
    String insumo(String nombre){return "{\"nombre\":\""+nombre+"\",\"categoriaId\":"+categoria+",\"unidadMedida\":\"KG\",\"stockActual\":4,\"stockMinimo\":2,\"stockCritico\":1,\"costoUnitario\":3,\"fechaCaducidad\":\"2027-01-01\",\"proveedores\":[{\"proveedorId\":"+proveedor+",\"precioUnitario\":3.5,\"esPrincipal\":true}]}";}
    String usuario(){return "{\"dni\":\"55550001\",\"nombreCompleto\":\"Personal QA\",\"email\":\"personal.qa@example.com\",\"password\":\"Prueba12345\"}";}
    long crearUsuario()throws Exception{return json.readTree(mvc.perform(post("/api/admin/usuarios").header("Authorization",admin)
        .contentType("application/json").content(usuario())).andExpect(status().isCreated()).andExpect(jsonPath("$.password").doesNotExist())
        .andReturn().getResponse().getContentAsString()).path("id").asLong();}
    long venta()throws Exception{
        String cuerpo="{\"venta\":{\"tipoVenta\":\"LOCAL\",\"mesa\":2},\"detalles\":[{\"bebida\":{\"id\":"+bebida+"},\"cantidad\":1}]}";
        return json.readTree(mvc.perform(post("/api/empleado/ventas/registrar").header("Authorization",empleado)
            .contentType("application/json").content(cuerpo)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("id").asLong();
    }
    @Test void permisosAdministrativosDenieganEmpleadoYAnonimo()throws Exception{
        for(String ruta:new String[]{"/api/admin/auditoria","/api/admin/usuarios","/api/admin/proveedores","/api/productos","/api/admin/inventario","/api/admin/reportes/kardex","/api/admin/dashboard/metricas"}){
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
            mvc.perform(get(ruta).header("Authorization",empleado)).andExpect(status().isForbidden());
        }
    }
    @Test void proveedorSeCreaActualizaYEliminaSinReferencias()throws Exception{
        long id=crearProveedor().path("id").asLong();
        mvc.perform(put("/api/admin/proveedores/"+id).header("Authorization",admin).contentType("application/json")
            .content("{\"nombre\":\"Proveedor actualizado\",\"ruc\":\"20987654321\",\"telefono\":\"999777666\",\"direccion\":\"Direccion QA\",\"contactoNombre\":\"Compras QA\",\"estado\":\"ACTIVO\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Proveedor actualizado"));
        mvc.perform(get("/api/admin/proveedores").header("Authorization",admin)).andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id=="+id+")]").isNotEmpty());
        mvc.perform(delete("/api/admin/proveedores/"+id).header("Authorization",admin)).andExpect(status().isOk());
        em.flush();assertThat(db.queryForObject("SELECT COUNT(*) FROM proveedor WHERE id=?",Integer.class,id)).isZero();
    }
    @Test void proveedorConReferenciasSeInactivaSinRomperRelacion()throws Exception{
        long id=crearProveedor().path("id").asLong();
        db.update("INSERT INTO producto_proveedor(producto_id,proveedor_id,precio_unitario,es_principal) VALUES (?,?,3,true)",producto,id);
        em.flush();em.clear();
        long relaciones=db.queryForObject("SELECT COUNT(*) FROM producto_proveedor WHERE proveedor_id=?",Long.class,id);
        mvc.perform(delete("/api/admin/proveedores/"+id).header("Authorization",admin)).andExpect(status().isOk());
        em.flush();assertThat(db.queryForObject("SELECT estado FROM proveedor WHERE id=?",String.class,id)).isEqualTo("INACTIVO");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM producto_proveedor WHERE proveedor_id=?",Long.class,id)).isEqualTo(relaciones);
    }
    @Test void crudInsumoConservaUnidadCostosYProveedor()throws Exception{
        long id=json.readTree(mvc.perform(post("/api/productos").header("Authorization",admin).contentType("application/json").content(insumo("Insumo QA")))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.unidadMedida").value("KG")).andReturn().getResponse().getContentAsString()).path("id").asLong();
        em.flush();em.clear();
        mvc.perform(get("/api/productos/"+id).header("Authorization",admin)).andExpect(status().isOk()).andExpect(jsonPath("$.proveedores[0].esPrincipal").value(true));
        mvc.perform(put("/api/productos/"+id).header("Authorization",admin).contentType("application/json")
            .content(insumo("Insumo editado").replace("3.5","4.25").replace("true","false")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Insumo editado"))
            .andExpect(jsonPath("$.proveedores[0].precioUnitario").value(4.25))
            .andExpect(jsonPath("$.proveedores[0].esPrincipal").value(false));
        em.flush();assertThat(db.queryForObject("SELECT COUNT(*) FROM producto_proveedor WHERE producto_id=?",Integer.class,id)).isEqualTo(1);
        em.clear();
        mvc.perform(get("/api/productos/"+id).header("Authorization",admin))
            .andExpect(status().isOk()).andExpect(jsonPath("$.proveedores[0].precioUnitario").value(4.25))
            .andExpect(jsonPath("$.proveedores[0].esPrincipal").value(false));
        mvc.perform(get("/api/productos/buscar").param("nombre","Insumo editado").header("Authorization",admin)).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get("/api/productos/categoria/"+categoria).header("Authorization",admin)).andExpect(status().isOk());
        mvc.perform(get("/api/productos").header("Authorization",admin)).andExpect(status().isOk());
        mvc.perform(delete("/api/productos/"+id).header("Authorization",admin)).andExpect(status().isNoContent());
        mvc.perform(get("/api/productos/"+id).header("Authorization",admin)).andExpect(status().isNotFound());
    }
    @Test void altaInvalidaNoPersisteUsuarioNiInsumo()throws Exception{
        long antes=db.queryForObject("SELECT COUNT(*) FROM usuario",Long.class);
        mvc.perform(post("/api/admin/usuarios").header("Authorization",admin).contentType("application/json").content("{\"dni\":\"1\",\"email\":\"no-correo\"}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        mvc.perform(post("/api/productos").header("Authorization",admin).contentType("application/json").content("{}" )).andExpect(status().isBadRequest());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM usuario",Long.class)).isEqualTo(antes);
    }
    @Test void usuarioSeEditaConPasswordCifradaYSeInactiva()throws Exception{
        long id=crearUsuario();
        String cuerpo=usuario().replace("Personal QA","Personal editado").replace("Prueba12345","NuevaClave123");
        mvc.perform(put("/api/admin/usuarios/"+id).header("Authorization",admin).contentType("application/json").content(cuerpo))
            .andExpect(status().isOk()).andExpect(jsonPath("$.nombreCompleto").value("Personal editado")).andExpect(jsonPath("$.password").doesNotExist());
        em.flush();assertThat(encoder.matches("NuevaClave123",db.queryForObject("SELECT password FROM usuario WHERE id=?",String.class,id))).isTrue();
        mvc.perform(get("/api/admin/usuarios").header("Authorization",admin).param("busqueda","55550001").param("estado","ACTIVO").param("tamano","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1)).andExpect(jsonPath("$.contenido[0].dni").value("55550001"));
        mvc.perform(delete("/api/admin/usuarios/"+id).header("Authorization",admin)).andExpect(status().isOk());
        em.flush();assertThat(db.queryForObject("SELECT estado FROM usuario WHERE id=?",String.class,id)).isEqualTo("INACTIVO");
    }
    @Test void duplicadosYAutoproteccionNoCambianAdministrador()throws Exception{
        crearUsuario();mvc.perform(post("/api/admin/usuarios").header("Authorization",admin).contentType("application/json").content(usuario())).andExpect(status().isConflict());
        long id=db.queryForObject("SELECT id FROM usuario WHERE dni='12345678'",Long.class);
        mvc.perform(delete("/api/admin/usuarios/"+id).header("Authorization",admin)).andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/usuarios/"+id+"/rol").header("Authorization",admin).contentType("application/json").content("{\"rol\":\"EMPLEADO\"}"))
            .andExpect(status().isBadRequest());
        assertThat(db.queryForObject("SELECT rol FROM usuario WHERE id=?",String.class,id)).isEqualTo("ADMIN");
    }
    @Test void cambioDeRolValidaValoresYActualizaUsuarioAjeno()throws Exception{
        long id=crearUsuario();
        for(String rol:new String[]{"","DESCONOCIDO"}) mvc.perform(put("/api/admin/usuarios/"+id+"/rol").header("Authorization",admin).contentType("application/json").content("{\"rol\":\""+rol+"\"}" )).andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/usuarios/"+id+"/rol").header("Authorization",admin).contentType("application/json").content("{\"rol\":\"ADMIN\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("ADMIN"));
    }
    @Test void reposicionSeReflejaEnStockKardexYExportacion()throws Exception{
        BigDecimal antes=db.queryForObject("SELECT stock_actual FROM producto WHERE id=?",BigDecimal.class,producto);
        mvc.perform(post("/api/admin/inventario/reabastecer").header("Authorization",admin).contentType("application/json")
            .content("{\"productoId\":"+producto+",\"cantidad\":2.5,\"motivo\":\"Reposicion QA\",\"comprobante\":\"QA-01\",\"proveedorId\":"+proveedor+",\"fechaCaducidad\":\"2027-01-01\"}"))
            .andExpect(status().isOk());em.flush();
        assertThat(db.queryForObject("SELECT stock_actual FROM producto WHERE id=?",BigDecimal.class,producto)).isEqualByComparingTo(antes.add(new BigDecimal("2.5")));
        mvc.perform(get("/api/admin/inventario").header("Authorization",admin).param("busqueda","Naranja").param("categoriaId",Long.toString(categoria)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].unidadMedida").exists());
        mvc.perform(get("/api/admin/inventario/critico").header("Authorization",admin)).andExpect(status().isOk());
        mvc.perform(get("/api/admin/inventario/bajo").header("Authorization",admin)).andExpect(status().isOk());
        mvc.perform(get("/api/admin/reportes/kardex").header("Authorization",admin).param("productoId",Long.toString(producto)).param("tipo","INGRESO"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        String csv=mvc.perform(get("/api/admin/reportes/kardex/csv").header("Authorization",admin).param("productoId",Long.toString(producto)))
            .andExpect(status().isOk()).andExpect(header().string("Content-Disposition",org.hamcrest.Matchers.containsString("kardex_reporte.csv")))
            .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFFFecha/Hora;").contains("Naranja","Reposicion QA");
    }
    @Test void ventaPagadaAlimentaDashboardRankingReporteYDetalle()throws Exception{
        long id=venta();
        mvc.perform(post("/api/empleado/ventas/pago").header("Authorization",empleado).contentType("application/json")
            .content("{\"ventaId\":"+id+",\"montoPagado\":20,\"tipoPago\":\"EFECTIVO\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.vuelto").value(1.12));em.flush();
        mvc.perform(get("/api/admin/dashboard/metricas").header("Authorization",admin)).andExpect(status().isOk()).andExpect(jsonPath("$.ventasHoy").value(org.hamcrest.Matchers.greaterThanOrEqualTo(18.88)));
        String inicio=LocalDate.now().atStartOfDay().toString(),fin=LocalDate.now().plusDays(1).atStartOfDay().toString();
        mvc.perform(get("/api/admin/reportes/ranking").header("Authorization",admin).param("inicio",inicio).param("fin",fin)).andExpect(status().isOk()).andExpect(jsonPath("$[?(@.bebidaId=="+bebida+")]").isNotEmpty());
        mvc.perform(get("/api/admin/reportes/ventas").header("Authorization",admin).param("inicio",inicio).param("fin",fin)).andExpect(status().isOk()).andExpect(jsonPath("$.totalTransacciones").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        mvc.perform(get("/api/admin/reportes/valorizacion").header("Authorization",admin)).andExpect(status().isOk());
        mvc.perform(get("/api/empleado/ordenes/"+id+"/detalle").header("Authorization",empleado)).andExpect(status().isOk()).andExpect(jsonPath("$[0].cantidad").value(1));
        mvc.perform(get("/api/empleado/ordenes/"+id+"/detalle").header("Authorization",admin)).andExpect(status().isOk());
        mvc.perform(get("/api/empleado/ordenes/"+id+"/detalle").header("Authorization","Bearer "+jwt.generateToken("11111111","EMPLEADO"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/empleado/ordenes/historial").header("Authorization",empleado)).andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id=="+id+")]").isNotEmpty());
        mvc.perform(get("/api/admin/ventas").header("Authorization",admin).param("fecha",LocalDate.now().toString()).param("estado","PAGADO"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[?(@.id=="+id+")]").isNotEmpty());
    }
    @Test void menuRecetaYVueltoTienenRespuestasComprobables()throws Exception{
        mvc.perform(get("/api/empleado/menu/bebidas").header("Authorization",empleado)).andExpect(status().isOk()).andExpect(jsonPath("$[0].precio").exists());
        mvc.perform(get("/api/empleado/menu/receta/"+bebida).header("Authorization",empleado)).andExpect(status().isOk()).andExpect(jsonPath("$[0].cantidad").exists());
        mvc.perform(get("/api/empleado/menu/receta/99999999").header("Authorization",empleado)).andExpect(status().isNoContent());
        mvc.perform(get("/api/empleado/ordenes/99999999/detalle").header("Authorization",empleado)).andExpect(status().isNotFound());
        mvc.perform(post("/api/empleado/ventas/vuelto").header("Authorization",empleado).contentType("application/json").content("{\"total\":18.88,\"recibido\":20}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.vuelto").value(1.12));
        mvc.perform(post("/api/empleado/ventas/vuelto").header("Authorization",empleado).contentType("application/json").content("{}" )).andExpect(status().isBadRequest());
    }
    @Test void fidelidadPersisteVisitaYReiniciaAlAlcanzarUmbral()throws Exception{
        long id=json.readTree(mvc.perform(post("/api/empleado/fidelidad/registrar").header("Authorization",empleado).contentType("application/json")
            .content("{\"nombre\":\"Cliente QA\",\"dni\":\"55550002\",\"umbralPremio\":2}" )).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("id").asLong();
        mvc.perform(post("/api/empleado/fidelidad/"+id+"/visita").header("Authorization",empleado)).andExpect(status().isOk()).andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("Total de visitas actuales: 1")));
        mvc.perform(post("/api/empleado/fidelidad/"+id+"/visita").header("Authorization",empleado)).andExpect(status().isOk()).andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("bebida gratuita")));
        em.flush();assertThat(db.queryForObject("SELECT visitas FROM cliente_fidelidad WHERE id=?",Integer.class,id)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM visita_cliente WHERE cliente_fidelidad_id=?",Integer.class,id)).isEqualTo(2);
        mvc.perform(post("/api/empleado/fidelidad/99999999/visita").header("Authorization",empleado)).andExpect(status().isBadRequest());
    }

    @Test void editarInsumoNoSobrescribeStockNiUnidadYRegistraAuditoria()throws Exception {
        long id=json.readTree(mvc.perform(post("/api/productos").header("Authorization",admin).contentType("application/json").content(insumo("Prueba stock")))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("id").asLong();
        // Simula la confirmacion de la solicitud HTTP de alta antes del PUT siguiente.
        em.flush();em.clear();
        String modificado=insumo("Editado").replace("\"stockActual\":4","\"stockActual\":999").replace("\"KG\"","\"L\"");
        mvc.perform(put("/api/productos/"+id).header("Authorization",admin).contentType("application/json").content(modificado))
            .andExpect(status().isOk()).andExpect(jsonPath("$.stockActual").value(4)).andExpect(jsonPath("$.unidadMedida").value("KG"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM auditoria_evento WHERE entidad='PRODUCTO' AND entidad_id=?",Integer.class,String.valueOf(id))).isEqualTo(2);
        mvc.perform(get("/api/admin/auditoria").header("Authorization",admin)).andExpect(status().isOk()).andExpect(jsonPath("$.contenido").isArray());
    }
}
