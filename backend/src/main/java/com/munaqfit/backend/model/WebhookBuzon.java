package com.munaqfit.backend.model;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
@Getter @Setter @Entity @Table(name="webhook_buzon")
public class WebhookBuzon {
    @Id @Column(length=64) private String id;
    @Column(nullable=false,length=64) private String orderId;
    @Column(nullable=false) private LocalDateTime creadoEn=LocalDateTime.now();
    @Column(nullable=false) private LocalDateTime proximoIntento=LocalDateTime.now();
    @Column(nullable=false) private boolean procesado;
    @Column(nullable=false) private int intentos;
}
