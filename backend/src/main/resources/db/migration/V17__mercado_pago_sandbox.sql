-- Sesiones por enlace y operaciones idempotentes. Las tablas historicas se conservan.
CREATE TABLE sesion_pago (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    venta_id BIGINT NOT NULL UNIQUE,
    token VARCHAR(64) NOT NULL UNIQUE,
    solicitud_id VARCHAR(36) NOT NULL UNIQUE,
    huella_solicitud VARCHAR(64) NOT NULL,
    creada_en DATETIME NOT NULL,
    expira_en DATETIME NOT NULL,
    CONSTRAINT fk_sesion_pago_venta FOREIGN KEY (venta_id) REFERENCES venta(id)
);
CREATE TABLE intento_pago (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sesion_id BIGINT NOT NULL,
    idempotency_key VARCHAR(36) NOT NULL UNIQUE,
    metodo VARCHAR(20) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    proveedor_id VARCHAR(64) UNIQUE,
    mensaje VARCHAR(200),
    solicitud_proveedor TEXT,
    creado_en DATETIME NOT NULL,
    CONSTRAINT fk_intento_pago_sesion FOREIGN KEY (sesion_id) REFERENCES sesion_pago(id),
    INDEX idx_intento_pago_sesion (sesion_id, id)
);
