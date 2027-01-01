package com.example.finanzas.service;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.prestamo.CobroDTO;
import com.example.finanzas.dto.prestamo.PersonaDebeDTO;
import com.example.finanzas.dto.prestamo.PrestamoDTO;
import com.example.finanzas.dto.prestamo.PrestamoResponse;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;

import java.util.List;

/** Lo que le deben al usuario. */
public interface PrestamoService {

    List<PrestamoResponse> getTodos(UserEntity user);

    PrestamoResponse crear(PrestamoDTO dto, UserEntity user);

    PrestamoResponse editar(Long id, PrestamoDTO dto, UserEntity user);

    /** Sus movimientos se quedan y vuelven a contar como gasto e ingreso. */
    void borrar(Long id, UserEntity user);

    PrestamoResponse cobrar(Long id, CobroDTO dto, UserEntity user);

    /** Ese ingreso deja de ser la devolución y vuelve a contar como ingreso. */
    PrestamoResponse soltarCobro(Long id, Long transaccionId, UserEntity user);

    /** Lo que falta deja de esperarse y pasa a ser gasto del usuario, en la fecha del gasto con el que salió. */
    PrestamoResponse marcarPerdido(Long id, boolean perdido, UserEntity user);

    /** Apunta quién debe parte de un gasto que ya existe. Se suma a lo que ya se debiera de él. */
    void repartirGasto(Long transaccionId, List<PersonaDebeDTO> personas, UserEntity user);

    /** Crea un gasto y apunta quién debe parte de él: las dos cosas o ninguna. */
    TransaccionEntity crearGastoRepartido(Long cuentaId, TransaccionDTO gasto, UserEntity user);
}
