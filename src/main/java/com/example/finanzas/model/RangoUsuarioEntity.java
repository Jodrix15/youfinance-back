package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.util.UUID;

/** Lo que no se puede recalcular del rango: con cuál empezó, el mejor y de cuál ya se avisó. */
@Entity
@Table(name = "rango_usuario")
@Getter
@Setter
@NoArgsConstructor
public class RangoUsuarioEntity {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", columnDefinition = "CHAR(36)")
    private UUID userId;

    @Column(nullable = false)
    private int inicial;

    @Column(name = "inicial_mes", nullable = false)
    private LocalDate inicialMes;

    @Column(nullable = false)
    private int mejor;

    @Column(name = "mejor_mes", nullable = false)
    private LocalDate mejorMes;

    @Column(nullable = false)
    private int visto;

    @Column(name = "primera_vez", nullable = false)
    private boolean primeraVez;
}
