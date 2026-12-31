package com.example.finanzas.model.Gastos;

import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/** Enlace entre un movimiento y el mes de un recurrente que paga. No guarda importes. */
@Entity
@Table(name = "recurrente_pago")
@Getter
@Setter
@NoArgsConstructor
public class RecurrentePagoEntity {

    /** Un recibo se puede cargar algo antes o después, pero no a varios meses de distancia. */
    public static final int MESES_MARGEN = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "gasto_recurrente_id", nullable = false)
    private GastoRecurrenteEntity gastoRecurrente;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaccion_id", nullable = false)
    private TransaccionEntity transaccion;

    /** Día 1 del mes que se paga. */
    @Column(nullable = false)
    private LocalDate mes;

    /** 0 salvo en las partes que salen de partir el movimiento que pagaba el mes. */
    @Column(nullable = false)
    private int parte;

    /** Solo un gasto con fecha cercana puede pagar ese mes. */
    public static boolean puedePagar(TransaccionEntity t, YearMonth mes) {
        return t.getTipoMovimiento() == TipoMovimientoEnum.GASTO
                && t.getFechaTransaccion() != null
                && Math.abs(ChronoUnit.MONTHS.between(mes, YearMonth.from(t.getFechaTransaccion()))) <= MESES_MARGEN;
    }
}
