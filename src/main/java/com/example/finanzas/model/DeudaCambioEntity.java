package com.example.finanzas.model;

import com.example.finanzas.model.enums.TipoCambioDeudaEnum;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un cambio de lo pendiente de una deuda: un pago o un ajuste hecho al editarla. */
@Entity
@Table(name = "deuda_cambio")
@Getter
@Setter
@NoArgsConstructor
public class DeudaCambioEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "deuda_id", nullable = false)
    private DeudaEntity deuda;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoCambioDeudaEnum tipo;

    @Column(nullable = false)
    private LocalDate fecha;

    /** Lo que cambia lo pendiente: negativo en un pago. */
    @Column(nullable = false)
    private BigDecimal importe;

    /** Gasto con el que se pagó. Null en los ajustes o si el movimiento se borró. */
    @ManyToOne
    @JoinColumn(name = "transaccion_id")
    private TransaccionEntity transaccion;

    /** Si al movimiento del pago se le cambia la fecha, manda la suya. */
    @Transient
    public LocalDate getFechaReal() {
        return transaccion != null && transaccion.getFechaTransaccion() != null
                ? transaccion.getFechaTransaccion() : fecha;
    }
}
