package com.munaqfit.backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter @Entity @Table(name = "sesion_pago")
public class SesionPago {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @OneToOne(fetch = FetchType.LAZY) @JoinColumn(name = "venta_id", nullable = false, unique = true) private Venta venta;
    @Column(nullable = false, unique = true, length = 64) private String token;
    @Column(name = "solicitud_id", nullable = false, unique = true, length = 36) private String solicitudId;
    @Column(name = "huella_solicitud", nullable = false, length = 64) private String huellaSolicitud;
    @Column(name = "creada_en", nullable = false) private LocalDateTime creadaEn;
    @Column(name = "expira_en", nullable = false) private LocalDateTime expiraEn;
}
