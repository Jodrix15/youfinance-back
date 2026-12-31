package com.example.finanzas.repository;

import com.example.finanzas.model.TransaccionEntity;

import java.util.List;

public interface InsercionEnLote {

    /**
     * Inserta movimientos nuevos, varios por sentencia. Con {@code save} hay un
     * viaje a la base por movimiento (el id lo genera MySQL y Hibernate no puede
     * agruparlos), y con la base en otro servidor importar un extracto tarda
     * decenas de segundos. Las entidades no quedan con id ni gestionadas.
     */
    void insertarEnLote(List<TransaccionEntity> transacciones);
}
