package com.munaqfit.backend.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Getter @Setter @Entity @Table(name="sesion_auth")
public class SesionAuth {
    @Id @Column(length=36) private String id;
    @Column(nullable=false,length=100) private String sujeto;
    @Column(nullable=false,length=20) private String rol;
    @Column(nullable=false,unique=true,length=64) private String refreshHash;
    @Column(nullable=false) private LocalDateTime expiraEn;
    @Column(nullable=false) private boolean revocada;
    @Column(nullable=false) private LocalDateTime creadaEn=LocalDateTime.now();
}
