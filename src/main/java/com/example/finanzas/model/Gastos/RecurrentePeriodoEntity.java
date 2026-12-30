package com.example.finanzas.model.Gastos;

import com.example.finanzas.model.enums.FrecuenciaEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/**
 * Tramo de vida de un gasto recurrente: se abre al activarlo y se cierra al
 * darlo de baja. Un mismo gasto puede tener varios a lo largo del tiempo, así
 * que reactivar no pisa la información del tramo anterior.
 */
@Entity
@Table(name = "recurrente_periodo")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class RecurrentePeriodoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "gasto_recurrente_id", nullable = false)
    @JsonIgnore
    private GastoRecurrenteEntity gastoRecurrente;

    /** Fecha de alta del tramo; marca el día ancla en el que caen los cobros. */
    @Column(nullable = false)
    private LocalDate fechaInicio;

    /** Fecha de baja. Null mientras el periodo siga abierto (gasto activo). */
    private LocalDate fechaFin;

    @Transient
    public boolean isAbierto() {
        return fechaFin == null;
    }

    /** Hasta cuándo cuentan los cobros: hoy si sigue abierto, la baja si no. */
    @Transient
    public LocalDate getFechaReferencia() {
        return fechaFin != null ? fechaFin : LocalDate.now();
    }

    /**
     * Último cobro del tramo. No se almacena: los pagos caen el mismo día que
     * el alta, recortado si el mes es más corto (un 31 cobra el 28 en febrero
     * y vuelve al 31 en marzo). Null si aún no ha vencido ninguno, es decir,
     * si se dio de baja antes del primer pago.
     */
    @Transient
    public LocalDate getFechaUltimoPago() {
        if (frecuencia() == null || fechaInicio == null) {
            return null;
        }
        long vencidos = cobrosVencidos(getFechaReferencia());
        return vencidos == 0 ? null : fechaCobro(vencidos - 1);
    }

    /** Primer cobro posterior a {@code fecha}; el del alta si aún no ha vencido ninguno. */
    public LocalDate proximoCobroTras(LocalDate fecha) {
        if (frecuencia() == null || fechaInicio == null) {
            return null;
        }
        return fechaCobro(cobrosVencidos(fecha));
    }

    /** Cobros vencidos hasta {@code fecha}, incluida. */
    private long cobrosVencidos(LocalDate fecha) {
        if (fecha.isBefore(fechaInicio)) {
            return 0;
        }
        long n = switch (frecuencia()) {
            case MENSUAL -> ChronoUnit.MONTHS.between(YearMonth.from(fechaInicio), YearMonth.from(fecha));
            case ANUAL -> (long) fecha.getYear() - fechaInicio.getYear();
        };
        return fechaCobro(n).isAfter(fecha) ? n : n + 1;
    }

    /** Siempre desde el alta, para no arrastrar el recorte de un mes corto. */
    private LocalDate fechaCobro(long n) {
        return switch (frecuencia()) {
            case MENSUAL -> fechaInicio.plusMonths(n);
            case ANUAL -> fechaInicio.plusYears(n);
        };
    }

    private FrecuenciaEnum frecuencia() {
        return gastoRecurrente != null ? gastoRecurrente.getFrecuencia() : null;
    }
}
