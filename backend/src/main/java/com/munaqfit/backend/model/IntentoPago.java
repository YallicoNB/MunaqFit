package com.munaqfit.backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter @Entity @Table(name = "intento_pago")
public class IntentoPago {
    public enum Estado { PROCESANDO, PENDIENTE, APROBADO, RECHAZADO, ERROR }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "sesion_id", nullable = false) private SesionPago sesion;
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 36) private String idempotencyKey;
    @Column(nullable = false, length = 20) private String metodo;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private Estado estado;
    @Column(name = "proveedor_id", unique = true, length = 64) private String proveedorId;
    @Column(length = 200) private String mensaje;
    // Solo token de pago y datos ficticios. Nunca PAN, CVV, OTP ni Access Token.
    // Se elimina al alcanzar un resultado final; permite recuperar un timeout con la MISMA clave.
    @Column(name = "solicitud_proveedor", columnDefinition = "TEXT") private String solicitudProveedor;
    @Column(name = "creado_en", nullable = false) private LocalDateTime creadoEn;
}
