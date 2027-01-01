package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** Trofeo que el usuario ya ha conseguido. No se borra nunca, aunque esté en pausa. */
@Entity
@Table(name = "trofeo_usuario")
@Getter
@Setter
@NoArgsConstructor
public class TrofeoUsuarioEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(nullable = false, length = 40)
    private String codigo;

    /** Cuándo pasó, según el historial. */
    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false)
    private boolean visto;

    /** Desde cuándo está por debajo; solo en los que no se pueden recalcular mes a mes. */
    @Column(name = "bajo_desde")
    private LocalDate bajoDesde;
}
