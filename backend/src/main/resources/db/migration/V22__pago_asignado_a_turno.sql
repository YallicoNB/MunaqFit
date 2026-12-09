-- Un pago de efectivo pertenece a un único turno, incluso en cierres simultáneos.
-- Las ventas históricas y los cobros sin turno abierto conservan NULL.
ALTER TABLE pago ADD COLUMN caja_turno_id BIGINT NULL;
ALTER TABLE pago ADD CONSTRAINT fk_pago_caja_turno FOREIGN KEY (caja_turno_id) REFERENCES caja_turno(id);
CREATE INDEX idx_pago_caja_turno ON pago(caja_turno_id, estado);
