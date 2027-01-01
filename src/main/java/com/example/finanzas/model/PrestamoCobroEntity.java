package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Ingreso con el que vuelve un préstamo. Su importe es el del movimiento. */
@Entity
@Table(name = "prestamo_cobro")
@Getter
@Setter
@NoArgsConstructor
public class PrestamoCobroEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "prestamo_id", nullable = false)
    private PrestamoEntity prestamo;

    @ManyToOne(optional = false)
    @JoinColumn(name = "transaccion_id", nullable = false)
    private TransaccionEntity transaccion;
}
