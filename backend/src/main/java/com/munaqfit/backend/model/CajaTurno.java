package com.munaqfit.backend.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "caja_turno")
public class CajaTurno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoTurno estado = EstadoTurno.ABIERTO;

    @Column(name = "solicitud_apertura_id", nullable = false, unique = true, length = 36)
    private String solicitudAperturaId;

    @Column(name = "huella_apertura", nullable = false, length = 64)
    private String huellaApertura;

    @Column(name = "solicitud_cierre_id", unique = true, length = 36)
    private String solicitudCierreId;

    @Column(name = "huella_cierre", length = 64)
    private String huellaCierre;

    @Column(name = "abierto_en", nullable = false)
    private LocalDateTime abiertoEn;

    @Column(name = "cerrado_en")
    private LocalDateTime cerradoEn;

    @Column(name = "efectivo_inicial", nullable = false, precision = 12, scale = 2)
    private BigDecimal efectivoInicial;

    @Column(name = "ventas_efectivo", precision = 12, scale = 2)
    private BigDecimal ventasEfectivo;

    @Column(name = "efectivo_esperado", precision = 12, scale = 2)
    private BigDecimal efectivoEsperado;

    @Column(name = "efectivo_contado", precision = 12, scale = 2)
    private BigDecimal efectivoContado;

    @Column(name = "diferencia", precision = 12, scale = 2)
    private BigDecimal diferencia;

    @Column(name = "observacion", length = 255)
    private String observacion;

    public enum EstadoTurno {
        ABIERTO, CERRADO
    }
}