-- V20__auditoria_terminos_beneficios.sql
-- Propuesta Integrante 4: Persistencia de auditoría, versiones/aceptaciones de términos y canjes de beneficios.
-- Compatible con MySQL 8 y TiDB Cloud.

-- ============================================================================
-- 1. AUDITORÍA DE EVENTOS (Paquete 16)
-- ============================================================================
CREATE TABLE IF NOT EXISTS auditoria_evento (
    id VARCHAR(64) NOT NULL,
    actor_id BIGINT NULL,
    actor_tipo VARCHAR(30) NOT NULL,
    actor_identificador VARCHAR(100) NULL,
    accion VARCHAR(60) NOT NULL,
    entidad VARCHAR(60) NOT NULL,
    entidad_id VARCHAR(64) NULL,
    fecha_evento DATETIME NOT NULL,
    motivo VARCHAR(255) NULL,
    valor_anterior TEXT NULL,
    valor_nuevo TEXT NULL,
    CONSTRAINT pk_auditoria_evento PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_auditoria_evento_fecha ON auditoria_evento (fecha_evento);
CREATE INDEX idx_auditoria_evento_actor ON auditoria_evento (actor_tipo, actor_id, fecha_evento);
CREATE INDEX idx_auditoria_evento_entidad ON auditoria_evento (entidad, entidad_id, fecha_evento);

-- ============================================================================
-- 2. TÉRMINOS Y CONDICIONES + ACEPTACIÓN POR PEDIDO (Paquete 23)
-- ============================================================================
CREATE TABLE IF NOT EXISTS terminos_version (
    id BIGINT NOT NULL AUTO_INCREMENT,
    version VARCHAR(30) NOT NULL,
    titulo VARCHAR(150) NOT NULL,
    contenido TEXT NOT NULL,
    vigente_desde DATETIME NOT NULL,
    activo TINYINT(1) NOT NULL DEFAULT 0,
    creado_en DATETIME NOT NULL,
    CONSTRAINT pk_terminos_version PRIMARY KEY (id),
    CONSTRAINT uk_terminos_version_codigo UNIQUE (version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_terminos_version_activo ON terminos_version (activo, vigente_desde);

CREATE TABLE IF NOT EXISTS aceptacion_terminos (
    id BIGINT NOT NULL AUTO_INCREMENT,
    venta_id BIGINT NOT NULL,
    terminos_version_id BIGINT NOT NULL,
    version_aceptada VARCHAR(30) NOT NULL,
    cliente_cuenta_id BIGINT NULL,
    fecha_aceptacion DATETIME NOT NULL,
    origen VARCHAR(20) NULL,
    CONSTRAINT pk_aceptacion_terminos PRIMARY KEY (id),
    CONSTRAINT uk_aceptacion_venta_version UNIQUE (venta_id, terminos_version_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_aceptacion_terminos_cliente ON aceptacion_terminos (cliente_cuenta_id, fecha_aceptacion);

-- ============================================================================
-- 3. CONFIGURACIÓN Y REGISTRO DE CANJES DE BENEFICIOS (Paquete 25)
--    Nota: Las promociones nacen desactivadas (activo = 0) hasta aprobación.
-- ============================================================================
CREATE TABLE IF NOT EXISTS beneficio_regla (
    id BIGINT NOT NULL AUTO_INCREMENT,
    codigo VARCHAR(40) NOT NULL,
    nombre VARCHAR(100) NOT NULL,
    tipo_descuento ENUM('PORCENTAJE', 'MONTO_FIJO') NOT NULL,
    valor_descuento DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    umbral_pedidos INT NULL,
    acumulable TINYINT(1) NOT NULL DEFAULT 0,
    regla_29_febrero VARCHAR(30) NOT NULL DEFAULT '28_FEB',
    activo TINYINT(1) NOT NULL DEFAULT 0,
    vigente_desde DATETIME NULL,
    vigente_hasta DATETIME NULL,
    actualizado_en DATETIME NOT NULL,
    CONSTRAINT pk_beneficio_regla PRIMARY KEY (id),
    CONSTRAINT uk_beneficio_regla_codigo UNIQUE (codigo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS beneficio_canje (
    id BIGINT NOT NULL AUTO_INCREMENT,
    cliente_cuenta_id BIGINT NOT NULL,
    beneficio_codigo VARCHAR(40) NOT NULL,
    periodo_clave VARCHAR(20) NOT NULL,
    venta_id BIGINT NULL,
    monto_descuento DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    estado ENUM('RESERVADO', 'APLICADO', 'ANULADO') NOT NULL DEFAULT 'RESERVADO',
    fecha_canje DATETIME NOT NULL,
    CONSTRAINT pk_beneficio_canje PRIMARY KEY (id),
    CONSTRAINT uk_beneficio_canje_cliente_periodo UNIQUE (cliente_cuenta_id, beneficio_codigo, periodo_clave)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_beneficio_canje_venta ON beneficio_canje (venta_id);

-- ============================================================================
-- 4. CLAVES FORÁNEAS SEPARADAS (Compatibilidad TiDB / MySQL 8)
-- ============================================================================
ALTER TABLE aceptacion_terminos
    ADD CONSTRAINT fk_aceptacion_terminos_venta
    FOREIGN KEY (venta_id) REFERENCES venta (id);

ALTER TABLE aceptacion_terminos
    ADD CONSTRAINT fk_aceptacion_terminos_version
    FOREIGN KEY (terminos_version_id) REFERENCES terminos_version (id);

ALTER TABLE aceptacion_terminos
    ADD CONSTRAINT fk_aceptacion_terminos_cliente
    FOREIGN KEY (cliente_cuenta_id) REFERENCES cliente_cuenta (id);

ALTER TABLE beneficio_canje
    ADD CONSTRAINT fk_beneficio_canje_cliente
    FOREIGN KEY (cliente_cuenta_id) REFERENCES cliente_cuenta (id);

ALTER TABLE beneficio_canje
    ADD CONSTRAINT fk_beneficio_canje_venta
    FOREIGN KEY (venta_id) REFERENCES venta (id);