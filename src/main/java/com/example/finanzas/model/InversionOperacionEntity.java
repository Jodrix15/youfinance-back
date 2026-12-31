package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Una compra, venta, aportación o retirada. Se conserva aunque la posición ya no
 * exista: por eso guarda su id y su nombre, y no una relación.
 */
@Entity
@Table(name = "inversion_operacion")
@Getter
@Setter
@NoArgsConstructor
public class InversionOperacionEntity {

    /** Compra y venta van por unidades; aportación y retirada, por importe. */
    public enum Tipo { COMPRA, VENTA, APORTACION, RETIRADA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(name = "inversion_id", nullable = false)
    private Long inversionId;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 20)
    private String codigo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Tipo tipo;

    @Column(nullable = false)
    private LocalDate fecha;

    private BigDecimal cantidad;
    private BigDecimal precio;

    /** Sin comisión ni impuestos. Siempre positivo. */
    @Column(nullable = false)
    private BigDecimal importe;

    private BigDecimal comision;
    private BigDecimal impuestos;

    /** Al vender o retirar, lo que baja el aportado: con ello se sabe la ganancia realizada. */
    @Column(name = "aportado_baja")
    private BigDecimal aportadoBaja;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cuenta_id")
    private CuentaEntity cuenta;

    /** Movimiento de efectivo que generó. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaccion_id")
    private TransaccionEntity transaccion;
}
