package com.example.finanzas.model;

import com.example.finanzas.model.enums.TipoMovimientoEnum;
import jakarta.persistence.*;
import lombok.*;

import org.hibernate.annotations.Formula;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "transaccion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TransaccionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Enumerated(EnumType.STRING)
    private TipoMovimientoEnum tipoMovimiento;

    /** Nula en las transferencias: un traspaso entre cuentas propias no se categoriza. */
    @ManyToOne
    @JoinColumn(name = "categoria_id")
    private CategoriaEntity categoria;

    @Column(nullable = false)
    private BigDecimal importe;

    private String descripcion;

    private LocalDate fechaTransaccion;

    @ManyToOne
    @JoinColumn(name = "cuenta_id", nullable = false)
    private CuentaEntity cuenta;

    /**
     * Identificador compartido por los dos apuntes de una misma transferencia.
     * Null en gastos, ingresos e inversiones.
     */
    @Column(name = "transferencia_id", length = 36)
    private String transferenciaId;

    /**
     * La otra cuenta implicada en la transferencia (destino en el apunte de
     * salida, origen en el de entrada). Se guarda desnormalizada para poder
     * pintar "Transferencia a Ahorro" sin un self-join.
     */
    @ManyToOne
    @JoinColumn(name = "cuenta_contrapartida_id")
    private CuentaEntity cuentaContrapartida;

    /**
     * Posición que ha dado este dividendo o interés. Es solo su id: lo cobrado
     * no se olvida al vender o borrar la posición.
     */
    @Column(name = "inversion_id")
    private Long inversionId;

    /** Hucha con la que se ha pagado este gasto. Null = con lo libre de la cuenta. */
    @ManyToOne
    @JoinColumn(name = "hucha_id")
    private HuchaEntity hucha;

    /**
     * La parte que es gasto o ingreso del usuario, con signo: sin lo que otros le deben de este
     * gasto, y 0 si el ingreso es dinero que le devuelven. Lo dado por perdido vuelve a ser suyo.
     * Es lo que se suma en gastos, ingresos y presupuestos; los saldos usan {@link #importe}.
     */
    @Formula("""
            (case when exists (select 1 from prestamo_cobro pc where pc.transaccion_id = id) then 0
            else importe + coalesce((select sum(case when p.perdido_el is null then p.importe else
              coalesce((select sum(tc.importe) from prestamo_cobro pd join transaccion tc on tc.id = pd.transaccion_id
                where pd.prestamo_id = p.id), 0) end)
              from prestamo p where p.transaccion_id = id), 0) end)""")
    private BigDecimal propio;

    // El importe ya se guarda con signo (gasto/inversión en negativo), así que
    // aquí solo se devuelve tal cual. Se mantiene el método por compatibilidad
    // con el cálculo de saldos.
    @Transient
    public BigDecimal getImporteConSigno() {
        return importe;
    }

    @Transient
    public boolean esTransferencia() {
        return tipoMovimiento == TipoMovimientoEnum.TRANSFERENCIA;
    }
}
