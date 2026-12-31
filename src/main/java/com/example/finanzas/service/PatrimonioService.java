package com.example.finanzas.service;

import com.example.finanzas.dto.patrimonio.*;
import com.example.finanzas.model.UserEntity;

import java.util.List;
import java.util.Set;

/** Sección Cuentas: todo lo que el usuario tiene y debe, hoy y en el pasado. */
public interface PatrimonioService {

    enum Rango { M1, M3, M6, ANIO, A1, TODO }

    enum Paso { AUTO, MES, TRIMESTRE }

    PatrimonioResponse getActual(UserEntity user);

    /**
     * @param solo claves de los elementos que cuentan; vacío = todos los que cuentan en el patrimonio.
     */
    EvolucionResponse getEvolucion(UserEntity user, Rango rango, Paso paso, Set<String> solo);

    void cambiarElemento(String clave, CambiarElementoDTO dto, UserEntity user);

    /** Valor de las posiciones de una cuenta al acabar cada uno de los últimos 12 meses completos. */
    List<ValorMesResponse> getValores(String clave, UserEntity user);

    List<ValorMesResponse> corregirValores(String clave, CorregirValoresDTO dto, UserEntity user);

    GrupoResponse crearGrupo(GrupoDTO dto, UserEntity user);

    GrupoResponse renombrarGrupo(Long id, GrupoDTO dto, UserEntity user);

    /** Sus cuentas vuelven al grupo de su tipo. */
    void borrarGrupo(Long id, UserEntity user);
}
