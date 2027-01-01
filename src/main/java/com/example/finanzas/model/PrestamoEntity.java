package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Dinero del usuario que tiene otra persona. No cuenta en el patrimonio hasta que vuelve. */
@Entity
@Table(name = "prestamo")
@Getter
@Setter
@NoArgsConstructor
public class PrestamoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(nullable = false, length = 80)
    private String quien;

    private String motivo;

    @Column(nullable = false)
    private BigDecimal importe;

    @Column(nullable = false)
    private LocalDate fecha;

    private LocalDate prevista;

    @Column(name = "perdido_el")
    private LocalDate perdidoEl;

    /** Gasto con el que salió el dinero. Null si no está apuntado. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaccion_id")
    private TransaccionEntity transaccion;

    @OneToMany(mappedBy = "prestamo", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PrestamoCobroEntity> cobros = new ArrayList<>();

    public BigDecimal devuelto() {
        return cobros.stream()
                .map(c -> c.getTransaccion().getImporte())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Lo que falta por volver. Lo dado por perdido ya no se espera. */
    public BigDecimal pendiente() {
        return perdidoEl != null ? BigDecimal.ZERO : importe.subtract(devuelto());
    }

    public BigDecimal perdido() {
        return perdidoEl != null ? importe.subtract(devuelto()) : BigDecimal.ZERO;
    }
}
