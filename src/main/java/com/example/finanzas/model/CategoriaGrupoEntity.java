package com.example.finanzas.model;

import com.example.finanzas.model.enums.TipoMovimientoEnum;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Grupo de categorías de un mismo tipo (p. ej. «Vivienda»). Solo ordena: no cambia ninguna cifra. */
@Entity
@Table(name = "categoria_grupo")
@Getter
@Setter
@NoArgsConstructor
public class CategoriaGrupoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserEntity user;

    @Column(nullable = false, length = 40)
    private String nombre;

    @Column(name = "tipo_movimiento", nullable = false, columnDefinition = "varchar(20)")
    @Enumerated(EnumType.STRING)
    private TipoMovimientoEnum tipo;

    @Column(nullable = false)
    private int orden;
}
