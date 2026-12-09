-- ============================================================
-- V19__caja_turnos.sql
-- Modulo de Caja Minima por Turno (Pendiente #14).
-- Compatible con MySQL 8 y TiDB. No altera tablas historicas.
-- ============================================================

CREATE TABLE caja_turno (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    version               BIGINT         NOT NULL DEFAULT 0,
    usuario_id            BIGINT         NOT NULL,
    estado                VARCHAR(20)    NOT NULL DEFAULT 'ABIERTO',
    usuario_abierto_id    BIGINT         GENERATED ALWAYS AS (IF(estado = 'ABIERTO', usuario_id, NULL)) STORED,
    solicitud_apertura_id VARCHAR(36)    NOT NULL UNIQUE,
    huella_apertura       VARCHAR(64)    NOT NULL,
    solicitud_cierre_id   VARCHAR(36)    NULL UNIQUE,
    huella_cierre         VARCHAR(64)    NULL,
    abierto_en            DATETIME       NOT NULL,
    cerrado_en            DATETIME       NULL,
    efectivo_inicial      DECIMAL(12, 2) NOT NULL,
    ventas_efectivo       DECIMAL(12, 2) NULL,
    efectivo_esperado     DECIMAL(12, 2) NULL,
    efectivo_contado      DECIMAL(12, 2) NULL,
    diferencia            DECIMAL(12, 2) NULL,
    observacion           VARCHAR(255)   NULL,
    CONSTRAINT fk_caja_turno_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT uq_caja_turno_usuario_abierto UNIQUE (usuario_abierto_id),
    CONSTRAINT chk_caja_turno_efectivo_inicial CHECK (efectivo_inicial >= 0),
    CONSTRAINT chk_caja_turno_efectivo_contado CHECK (efectivo_contado IS NULL OR efectivo_contado >= 0),
    INDEX idx_caja_turno_usuario_estado (usuario_id, estado),
    INDEX idx_caja_turno_abierto_en (abierto_en)
) ENGINE=InnoDB;