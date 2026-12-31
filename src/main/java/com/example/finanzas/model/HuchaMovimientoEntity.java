package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dinero que entra o sale de una hucha sin salir de su cuenta. No es gasto, ingreso ni transferencia. */
@Entity
@Table(name = "hucha_movimiento")
@Getter
@Setter
@NoArgsConstructor
public class HuchaMovimientoEntity {

    /** INICIAL: lo que ya había al crearla. ARCHIVO: lo que vuelve a lo libre al archivarla. */
    public enum Origen { INICIAL, ASIGNADO, IMPORTADO, ARCHIVO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hucha_id", nullable = false)
    private HuchaEntity hucha;

    @Column(nullable = false)
    private LocalDate fecha;

    /** Positivo si entra en la hucha y negativo si sale. */
    @Column(nullable = false)
    private BigDecimal importe;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Origen origen;

    private String descripcion;

    @Column(name = "en_presupuesto", nullable = false)
    private boolean enPresupuesto;

    /** El mismo en los dos lados cuando pasa de una hucha a otra. */
    @Column(name = "traspaso_id", length = 36, columnDefinition = "char(36)")
    private String traspasoId;

    public HuchaMovimientoEntity(HuchaEntity hucha, LocalDate fecha, BigDecimal importe, Origen origen) {
        this.hucha = hucha;
        this.fecha = fecha;
        this.importe = importe;
        this.origen = origen;
    }
}
