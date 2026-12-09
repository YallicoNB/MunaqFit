package com.munaqfit.backend.service;

import lombok.extern.slf4j.Slf4j;

import com.munaqfit.backend.dto.ProductoRequestDTO;
import com.munaqfit.backend.model.Categoria;
import com.munaqfit.backend.model.Producto;
import com.munaqfit.backend.model.ProductoProveedor;
import com.munaqfit.backend.model.Proveedor;
import com.munaqfit.backend.repository.CategoriaRepository;
import com.munaqfit.backend.repository.ProductoProveedorRepository;
import com.munaqfit.backend.repository.ProductoRepository;
import com.munaqfit.backend.repository.ProveedorRepository;
import com.munaqfit.backend.util.Sanitizacion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class ProductoService {

    private final ProductoRepository productoRepository;
    private final AuditoriaService auditoria;
    private final CategoriaRepository categoriaRepository;
    private final ProveedorRepository proveedorRepository;
    private final ProductoProveedorRepository productoProveedorRepository;

    public ProductoService(ProductoRepository productoRepository, 
                           CategoriaRepository categoriaRepository,
                           ProveedorRepository proveedorRepository,
                           ProductoProveedorRepository productoProveedorRepository, AuditoriaService auditoria) {
        this.auditoria=auditoria;
        this.productoRepository = productoRepository;
        this.categoriaRepository = categoriaRepository;
        this.proveedorRepository = proveedorRepository;
        this.productoProveedorRepository = productoProveedorRepository;
    }

    @Transactional
    public Producto crearProducto(ProductoRequestDTO request) {
        validar(request);
        Producto producto = new Producto();
        
        producto.setNombre(Sanitizacion.texto(request.getNombre()));
        producto.setStockActual(request.getStockActual()==null?java.math.BigDecimal.ZERO:request.getStockActual());
        producto.setStockMinimo(request.getStockMinimo());
        producto.setStockCritico(request.getStockCritico());
        producto.setCostoUnitario(request.getCostoUnitario());
        producto.setFechaCaducidad(request.getFechaCaducidad());
        producto.setUltimaReposicion(request.getUltimaReposicion());
        
        // Conversión limpia del Enum leyendo directamente desde la clase Producto
        if (request.getUnidadMedida() != null && !request.getUnidadMedida().isEmpty()) {
            producto.setUnidadMedida(Producto.UnidadMedida.valueOf(request.getUnidadMedida().toUpperCase()));
        }

        if (request.getCategoriaId() != null) {
            Categoria categoria = categoriaRepository.findById(request.getCategoriaId())
                .orElseThrow(() -> new RuntimeException("Categoría no encontrada"));
            producto.setCategoria(categoria);
        }

        Producto productoGuardado = productoRepository.save(producto);

        // Guardado completo de la tabla puente (con precio y esPrincipal)
        if (request.getProveedores() != null) {
            for (ProductoRequestDTO.ProveedorAsignadoDTO provReq : request.getProveedores()) {
                Proveedor proveedor = proveedorRepository.findById(provReq.getProveedorId())
                    .orElseThrow(() -> new com.munaqfit.backend.exception.CustomExceptions.NotFoundException("Proveedor no encontrado: " + provReq.getProveedorId()));
                
                ProductoProveedor relacion = new ProductoProveedor();
                relacion.setProducto(productoGuardado);
                relacion.setProveedor(proveedor);
                relacion.setPrecioUnitario(provReq.getPrecioUnitario());
                relacion.setEsPrincipal(provReq.getEsPrincipal() != null ? provReq.getEsPrincipal() : false);
                
                productoGuardado.getProductoProveedores().add(productoProveedorRepository.save(relacion));
            }
        }

        log.info("Producto creado: id={} nombre={}", productoGuardado.getId(), productoGuardado.getNombre());
        auditoria.registrar("CREAR","PRODUCTO",productoGuardado.getId());
        return productoGuardado;
    }

    @Transactional
    public Producto actualizarProducto(Long id, ProductoRequestDTO request) {
        validar(request);
        Producto producto = productoRepository.findById(id)
            .orElseThrow(() -> new com.munaqfit.backend.exception.CustomExceptions.NotFoundException("Producto no encontrado"));
            
        producto.setNombre(Sanitizacion.texto(request.getNombre()));
        // El stock cambia mediante movimientos de inventario.
        producto.setStockMinimo(request.getStockMinimo());
        producto.setStockCritico(request.getStockCritico());
        producto.setCostoUnitario(request.getCostoUnitario());



        // Conversión limpia del Enum leyendo directamente desde la clase Producto
        if (request.getCategoriaId() != null) {
            Categoria categoria = categoriaRepository.findById(request.getCategoriaId())
                .orElseThrow(() -> new RuntimeException("Categoría no encontrada"));
            producto.setCategoria(categoria);
        }

        Producto productoActualizado = productoRepository.save(producto);

        producto.getProductoProveedores().clear();
        // Hibernate ejecuta INSERT antes que DELETE al vaciar su cola. La misma
        // clave producto/proveedor debe liberarse antes de reconstruir la relacion.
        // El flush no confirma: un error posterior revierte toda la transaccion.
        productoProveedorRepository.flush();
        
        // Guardado completo de las nuevas relaciones
        if (request.getProveedores() != null) {
            for (ProductoRequestDTO.ProveedorAsignadoDTO provReq : request.getProveedores()) {
                Proveedor proveedor = proveedorRepository.findById(provReq.getProveedorId())
                    .orElseThrow(() -> new com.munaqfit.backend.exception.CustomExceptions.NotFoundException("Proveedor no encontrado: " + provReq.getProveedorId()));
                
                ProductoProveedor relacion = new ProductoProveedor();
                relacion.setProducto(productoActualizado);
                relacion.setProveedor(proveedor);
                relacion.setPrecioUnitario(provReq.getPrecioUnitario());
                relacion.setEsPrincipal(provReq.getEsPrincipal() != null ? provReq.getEsPrincipal() : false);
                
                productoActualizado.getProductoProveedores().add(productoProveedorRepository.save(relacion));
            }
        }

        log.info("Producto actualizado: id={} nombre={}", productoActualizado.getId(), productoActualizado.getNombre());
        auditoria.registrar("ACTUALIZAR","PRODUCTO",id);
        return productoActualizado;
    }

    @Transactional
    public void eliminarProducto(Long id) {
        Producto producto = productoRepository.findById(id)
            .orElseThrow(() -> new com.munaqfit.backend.exception.CustomExceptions.NotFoundException("Producto no encontrado"));
            
        productoProveedorRepository.deleteAll(producto.getProductoProveedores());
        productoRepository.deleteById(id);
        auditoria.registrar("ELIMINAR","PRODUCTO",id);
        log.info("Producto eliminado: id={}", id);
    }
    private void validar(ProductoRequestDTO r) {
        if(r.getStockCritico()!=null && r.getStockMinimo()!=null && r.getStockCritico().compareTo(r.getStockMinimo())>0)
            throw new IllegalArgumentException("El stock critico no puede superar el minimo.");
        if(r.getProveedores()!=null && r.getProveedores().stream().map(ProductoRequestDTO.ProveedorAsignadoDTO::getProveedorId).distinct().count()!=r.getProveedores().size())
            throw new IllegalArgumentException("No se permite repetir un proveedor.");
    }
}
