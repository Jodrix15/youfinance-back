package com.example.finanzas.model;

import jakarta.persistence.*;
import com.example.finanzas.model.enums.DivisaEnum;
import com.example.finanzas.model.enums.SectorEnum;
import com.example.finanzas.model.enums.ZonaEnum;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "inversion")
@Getter
@Setter
@NoArgsConstructor
public class InversionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Activo concreto (p. ej. "MSCI World"). Opcional: sin él se muestra la categoría. */
    @Column(name = "nombre", length = 120)
    private String nombre;

    /** Nombre para mostrar: el del activo o, si no tiene, el de la categoría. */
    @Transient
    public String getNombreVisible() {
        if (nombre != null && !nombre.isBlank()) return nombre;
        return categoria != null ? categoria.getNombreCategoria() : "#" + id;
    }

    @ManyToOne
    @JoinColumn(name = "categoria_id", nullable = false)
    private CategoriaEntity categoria;

    /**
     * Cuenta de inversión donde está la posición. Null en las inversiones
     * creadas antes de existir las cuentas de inversión ("sin cuenta").
     */
    @ManyToOne
    @JoinColumn(name = "cuenta_id")
    private CuentaEntity cuenta;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(name = "capital_aportado", nullable = false)
    private BigDecimal capitalAportado;

    @Column(name = "capital_total", nullable = false)
    private BigDecimal capitalTotal;

    /** ISIN o símbolo. Con un ISIN puede llegar el precio solo (PreciosAutomaticos). */
    @Column(name = "codigo", length = 20)
    private String codigo;

    /** Unidades (participaciones, acciones, monedas, gramos). Null = no se sabe o no tiene. */
    @Column(name = "cantidad")
    private BigDecimal cantidad;

    /** Último precio conocido de una unidad y su día. Null si no hay cantidad. */
    @Column(name = "precio")
    private BigDecimal precio;

    @Column(name = "precio_fecha")
    private LocalDate precioFecha;

    /** No tiene precio de mercado: el valor se escribe a mano a propósito, no porque falte la cantidad. */
    @Column(name = "no_cotiza", nullable = false)
    private boolean noCotiza;

    /** Lo ha elegido el usuario: el precio es el último cierre de su ISIN (PreciosAutomaticos). */
    @Column(name = "precio_automatico", nullable = false)
    private boolean precioAutomatico;

    /** Divisa de lo que hay dentro; null = sin indicar. Los importes no se convierten. */
    @Enumerated(EnumType.STRING)
    @Column(name = "divisa", length = 4)
    private DivisaEnum divisa;

    /** Porcentaje de cada zona. Suman 100 como mucho; lo que falta está sin indicar. */
    @ElementCollection
    @CollectionTable(name = "inversion_zona", joinColumns = @JoinColumn(name = "inversion_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "zona", length = 20)
    @Column(name = "porcentaje", nullable = false)
    @BatchSize(size = 100)
    private Map<ZonaEnum, BigDecimal> zonas = new HashMap<>();

    /** Igual que las zonas. */
    @ElementCollection
    @CollectionTable(name = "inversion_sector", joinColumns = @JoinColumn(name = "inversion_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "sector", length = 20)
    @Column(name = "porcentaje", nullable = false)
    @BatchSize(size = 100)
    private Map<SectorEnum, BigDecimal> sectores = new HashMap<>();

    /** Con cantidad, el valor es siempre cantidad × precio; sin ella, lo que escribió el usuario. */
    public boolean tieneCantidad() {
        return cantidad != null;
    }

    public void valorarPorPrecio() {
        capitalTotal = cantidad.multiply(precio).setScale(2, RoundingMode.HALF_UP);
    }

    // Valores derivados: se calculan a partir del capital, no se persisten
    // para evitar quedar desincronizados con capitalAportado / capitalTotal.

    @Transient
    public BigDecimal getPlusvalia() {
        if (capitalAportado == null || capitalTotal == null) {
            return null;
        }
        return capitalTotal.subtract(capitalAportado);
    }

    /** Lo que costó cada unidad de media; null sin cantidad. */
    @Transient
    public BigDecimal getPrecioMedio() {
        if (cantidad == null || cantidad.signum() == 0) {
            return null;
        }
        return capitalAportado.divide(cantidad, 8, RoundingMode.HALF_UP);
    }

    @Transient
    public BigDecimal getPorcentajePlusvalia() {
        if (capitalAportado == null || capitalTotal == null
                || capitalAportado.signum() == 0) {
            return null;
        }
        return getPlusvalia()
                .divide(capitalAportado, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
    }
}
