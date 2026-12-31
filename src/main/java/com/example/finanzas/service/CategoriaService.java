package com.example.finanzas.service;

import com.example.finanzas.dto.categoria.CrearCategoria;
import com.example.finanzas.dto.categoria.GrupoCategoriaDTO;
import com.example.finanzas.dto.categoria.OrdenarCategoriasDTO;
import com.example.finanzas.dto.categoria.UsoCategoriaResponse;
import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.CategoriaGrupoEntity;
import com.example.finanzas.model.UserEntity;

import java.util.List;

public interface CategoriaService {

    CategoriaEntity crear(CrearCategoria dto, UserEntity user);

    List<CategoriaEntity> listar(UserEntity user);

    CategoriaEntity actualizar(Long id, CrearCategoria dto, UserEntity user);

    List<CategoriaGrupoEntity> listarGrupos(UserEntity user);

    CategoriaGrupoEntity crearGrupo(GrupoCategoriaDTO dto, UserEntity user);

    CategoriaGrupoEntity renombrarGrupo(Long id, GrupoCategoriaDTO dto, UserEntity user);

    /** Borra el grupo; sus categorías se quedan sin grupo. */
    void eliminarGrupo(Long id, UserEntity user);

    /** Guarda el orden de los grupos y categorías de un tipo, y en qué grupo está cada una. */
    void ordenar(OrdenarCategoriasDTO dto, UserEntity user);

    /** Cuántas cosas usan cada categoría del usuario. Las que no se usan no salen. */
    List<UsoCategoriaResponse> usos(UserEntity user);

    /**
     * Borra la categoría. Si está en uso hace falta {@code destinoId}: todo lo que
     * la usa pasa antes a esa otra categoría, o no cambia nada.
     */
    void eliminar(Long id, Long destinoId, UserEntity user);
}
