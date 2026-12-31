package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Lo que valía una unidad de la posición desde ese día. */
@Entity
@Table(name = "inversion_precio")
@Getter
@Setter
@NoArgsConstructor
public class InversionPrecioEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inversion_id", nullable = false)
    private InversionEntity inversion;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false)
    private BigDecimal precio;
}
