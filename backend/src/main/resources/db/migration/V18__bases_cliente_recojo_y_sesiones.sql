-- Base compartida del integrante 1. No modifica ventas historicas ni sus pagos.
CREATE TABLE cliente_cuenta (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    celular VARCHAR(9) NOT NULL,
    email VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    fecha_nacimiento DATE NULL,
    creado_en DATETIME NOT NULL,
    intentos_fallidos INT NOT NULL DEFAULT 0,
    bloqueado_hasta DATETIME NULL
);
CREATE TABLE sesion_auth (
    id VARCHAR(36) PRIMARY KEY,
    sujeto VARCHAR(100) NOT NULL,
    rol VARCHAR(20) NOT NULL,
    refresh_hash VARCHAR(64) NOT NULL UNIQUE,
    expira_en DATETIME NOT NULL,
    revocada BOOLEAN NOT NULL DEFAULT FALSE,
    creada_en DATETIME NOT NULL,
    INDEX idx_sesion_auth_sujeto (sujeto)
);
ALTER TABLE venta MODIFY usuario_id BIGINT NULL;
ALTER TABLE venta MODIFY tipo_venta ENUM('LOCAL','DELIVERY','RECOJO') NOT NULL DEFAULT 'LOCAL';
ALTER TABLE venta
    ADD COLUMN origen VARCHAR(10) NOT NULL DEFAULT 'CAJA',
    ADD COLUMN cliente_cuenta_id BIGINT NULL,
    ADD COLUMN contacto_nombre VARCHAR(100) NULL,
    ADD COLUMN contacto_celular VARCHAR(9) NULL,
    ADD COLUMN contacto_email VARCHAR(100) NULL,
    ADD COLUMN estado_preparacion VARCHAR(20) NOT NULL DEFAULT 'NO_INICIADO',
    ADD COLUMN preparacion_minutos INT NOT NULL DEFAULT 10,
    ADD COLUMN listo_estimado_en DATETIME NULL;
-- TiDB valida las claves foraneas antes de crear columnas del mismo ALTER.
ALTER TABLE venta ADD CONSTRAINT fk_venta_cliente_cuenta
    FOREIGN KEY (cliente_cuenta_id) REFERENCES cliente_cuenta(id);
CREATE TABLE preparacion_evento (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    venta_id BIGINT NOT NULL,
    estado VARCHAR(20) NOT NULL,
    usuario_id BIGINT NULL,
    creado_en DATETIME NOT NULL,
    CONSTRAINT fk_preparacion_venta FOREIGN KEY (venta_id) REFERENCES venta(id),
    CONSTRAINT fk_preparacion_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    INDEX idx_preparacion_venta (venta_id, id)
);
CREATE TABLE solicitud_caja (
    solicitud_id VARCHAR(36) PRIMARY KEY,
    venta_id BIGINT NOT NULL UNIQUE,
    usuario_id BIGINT NOT NULL,
    huella VARCHAR(64) NOT NULL,
    CONSTRAINT fk_solicitud_caja_venta FOREIGN KEY (venta_id) REFERENCES venta(id),
    CONSTRAINT fk_solicitud_caja_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id)
);
INSERT INTO parametro (codigo,nombre,valor,tipo_dato,descripcion,vigencia_desde)
VALUES ('PREPARACION_MINUTOS','Tiempo aproximado de preparacion','10','ENTERO','Tiempo configurable para nuevos pedidos',CURRENT_TIMESTAMP);
CREATE TABLE webhook_buzon (
    id VARCHAR(64) PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    creado_en DATETIME NOT NULL,
    proximo_intento DATETIME NOT NULL,
    procesado BOOLEAN NOT NULL DEFAULT FALSE,
    intentos INT NOT NULL DEFAULT 0,
    INDEX idx_webhook_pendiente (procesado, proximo_intento)
);
