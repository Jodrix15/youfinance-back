package com.example.finanzas.model;

import com.example.finanzas.model.enums.FrecuenciaEnum;
import com.example.finanzas.model.enums.TipoDeudaEnum;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

@Entity
@Table(name = "deuda")
@Getter
@Setter
@NoArgsConstructor
public class DeudaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="nombre", nullable=false)
    private String nombreDeuda;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(nullable = false)
    private BigDecimal importe;

    @Column(nullable = false)
    private BigDecimal cantidadPagada = BigDecimal.ZERO;

    @Column(nullable = false)
    private String acreedor;

    private BigDecimal interes;

    @Enumerated(EnumType.STRING)
    private FrecuenciaEnum frecuencia;

    private BigDecimal cuota = BigDecimal.ZERO;

    private LocalDate fechaInicio;

    private LocalDate fechaVencimiento;

    /** Null en las deudas creadas antes de que existiera el campo. */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private TipoDeudaEnum tipo;

    /** No sale en la sección Cuentas, pero sigue contando en los totales. */
    @Column(nullable = false)
    private boolean oculta;

    /** Sale en la sección Cuentas, pero no cuenta en el patrimonio. */
    @Column(nullable = false)
    private boolean excluida;

    /** Grupo creado por el usuario. Null = el grupo de su tipo. */
    @ManyToOne
    @JoinColumn(name = "grupo_id")
    private GrupoCuentaEntity grupo;

    /** Desde qué día se sabe cuánto quedaba pendiente. */
    @Column(name = "historial_desde", nullable = false)
    private LocalDate historialDesde = LocalDate.now();

    /** True si la deuda ya existía antes de guardar el historial: lo anterior no se sabe. */
    @Column(name = "historial_incompleto", nullable = false)
    private boolean historialIncompleto;

    // Valores derivados: se calculan a partir de importe/interes/cantidadPagada, no se persisten
    // para evitar quedar desincronizados (mismo patron que InversionEntity.getPlusvalia).

    @Transient
    public BigDecimal getImporteTotal() {
        if (importe == null) {
            return null;
        }
        if (interes == null) {
            return importe;
        }
        BigDecimal intereses = importe.multiply(interes)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return importe.add(intereses);
    }

    @Transient
    public BigDecimal getCantidadPendiente() {
        BigDecimal total = getImporteTotal();
        if (total == null || cantidadPagada == null) {
            return null;
        }
        return total.subtract(cantidadPagada);
    }
}
