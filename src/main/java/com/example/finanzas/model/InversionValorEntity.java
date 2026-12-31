package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Cuánto valían las posiciones de una cuenta de inversión (sin su efectivo).
 * Vale desde su fecha hasta la de la fila siguiente.
 */
@Entity
@Table(name = "inversion_valor")
@Getter
@Setter
@NoArgsConstructor
public class InversionValorEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    /** Null = posiciones sin cuenta. */
    @ManyToOne
    @JoinColumn(name = "cuenta_id")
    private CuentaEntity cuenta;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false)
    private BigDecimal valor;

    /** Primer valor guardado de algo que ya existía: antes había dinero, pero no se sabe cuánto. */
    @Column(nullable = false)
    private boolean primera;
}
