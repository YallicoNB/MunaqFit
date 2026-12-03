package com.munaqfit.backend.model;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
@Getter @Setter @Entity @Table(name="preparacion_evento")
public class PreparacionEvento {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="venta_id",nullable=false) private Venta venta;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private Venta.EstadoPreparacion estado;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="usuario_id") private Usuario usuario;
    @Column(nullable=false) private LocalDateTime creadoEn=LocalDateTime.now();
}
