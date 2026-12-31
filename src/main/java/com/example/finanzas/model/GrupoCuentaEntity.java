package com.example.finanzas.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Grupo creado por el usuario para ordenar la sección Cuentas. Agrupa cuentas o deudas, no las dos cosas. */
@Entity
@Table(name = "grupo_cuenta")
@Getter
@Setter
@NoArgsConstructor
public class GrupoCuentaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(nullable = false, length = 60)
    private String nombre;

    @Column(name = "de_deudas", nullable = false)
    private boolean deDeudas;
}
