package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Valor que entra o sale de las posiciones de una cuenta sin ser ganancia ni pérdida. */
@Entity
@Table(name = "inversion_flujo")
@Getter
@Setter
@NoArgsConstructor
public class InversionFlujoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    /** Null = posiciones sin cuenta. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cuenta_id")
    private CuentaEntity cuenta;

    @Column(nullable = false)
    private LocalDate fecha;

    /** Positivo si entra; negativo si sale. */
    @Column(nullable = false)
    private BigDecimal importe;

    /** Null si no es una compra ni una venta: un alta, una baja o un cambio de cuenta. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "operacion_id")
    private InversionOperacionEntity operacion;
}
