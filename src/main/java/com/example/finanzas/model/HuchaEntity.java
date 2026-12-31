package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Parte del saldo de una cuenta apartada para algo. No cambia el saldo de la cuenta. */
@Entity
@Table(name = "hucha")
@Getter
@Setter
@NoArgsConstructor
public class HuchaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @ManyToOne(optional = false)
    @JoinColumn(name = "cuenta_id", nullable = false)
    private CuentaEntity cuenta;

    @Column(nullable = false, length = 80)
    private String nombre;

    @Column(nullable = false, length = 20)
    private String imagen;

    private BigDecimal meta;

    /** Día 1 del mes elegido. */
    @Column(name = "fecha_meta")
    private LocalDate fechaMeta;

    /** Lo que el usuario piensa apartar al mes. No se aparta solo. */
    @Column(name = "aportacion_mes")
    private BigDecimal aportacionMes;

    /** Gastar de ella baja lo avanzado: para las que se rellenan, como un fondo de emergencia. */
    @Column(name = "baja_al_gastar", nullable = false)
    private boolean bajaAlGastar;

    /** Es el saldo entero de su cuenta, que entonces no puede tener otras. */
    @Column(name = "toda_la_cuenta", nullable = false)
    private boolean todaLaCuenta;

    @Column(nullable = false)
    private int orden;

    @Column(name = "archivada_el")
    private LocalDate archivadaEl;

    public boolean estaArchivada() {
        return archivadaEl != null;
    }
}
