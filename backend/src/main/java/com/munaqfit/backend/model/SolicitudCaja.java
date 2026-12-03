package com.munaqfit.backend.model;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
@Getter @Setter @Entity @Table(name="solicitud_caja")
public class SolicitudCaja {
    @Id @Column(name="solicitud_id",length=36) private String solicitudId;
    @OneToOne(fetch=FetchType.LAZY) @JoinColumn(name="venta_id",nullable=false,unique=true) private Venta venta;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="usuario_id",nullable=false) private Usuario usuario;
    @Column(nullable=false,length=64) private String huella;
}
