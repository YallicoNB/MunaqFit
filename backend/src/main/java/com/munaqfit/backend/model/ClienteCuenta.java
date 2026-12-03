package com.munaqfit.backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.*;

@Getter @Setter @Entity @Table(name="cliente_cuenta")
public class ClienteCuenta {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,length=100) private String nombre;
    @Column(nullable=false,length=9) private String celular;
    @Column(nullable=false,unique=true,length=100) private String email;
    @JsonIgnore @Column(nullable=false) private String password;
    @Column(nullable=false) private boolean activo=true;
    private LocalDate fechaNacimiento;
    @Column(nullable=false) private LocalDateTime creadoEn=LocalDateTime.now();
    @Column(nullable=false) private int intentosFallidos;
    private LocalDateTime bloqueadoHasta;
}
