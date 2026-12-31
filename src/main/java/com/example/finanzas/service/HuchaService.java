package com.example.finanzas.service;

import com.example.finanzas.dto.hucha.ActividadHuchaResponse;
import com.example.finanzas.dto.hucha.AsignarDineroDTO;
import com.example.finanzas.dto.hucha.CrearHuchasDTO;
import com.example.finanzas.dto.hucha.EditarHuchaDTO;
import com.example.finanzas.dto.hucha.MovimientoDeHuchaResponse;
import com.example.finanzas.dto.hucha.ResumenHuchasResponse;
import com.example.finanzas.model.UserEntity;

import java.util.List;

public interface HuchaService {

    ResumenHuchasResponse resumen(UserEntity user);

    ActividadHuchaResponse actividad(Long id, UserEntity user);

    /** Lo último que ha entrado o salido de las huchas de una cuenta. */
    List<MovimientoDeHuchaResponse> movimientosDeCuenta(Long cuentaId, UserEntity user);

    void crear(CrearHuchasDTO dto, UserEntity user);

    void editar(Long id, EditarHuchaDTO dto, UserEntity user);

    void ordenar(List<Long> ids, UserEntity user);

    void asignar(AsignarDineroDTO dto, UserEntity user);

    /** Deshace una asignación. Si fue entre dos huchas, en las dos. */
    void borrarMovimiento(Long id, UserEntity user);

    /** Su dinero vuelve a lo libre y conserva la actividad. */
    void archivar(Long id, UserEntity user);

    void recuperar(Long id, UserEntity user);

    /** Sus gastos siguen en la cuenta, pagados con lo libre. */
    void borrar(Long id, UserEntity user);

    void usarCuenta(Long cuentaId, boolean paraHuchas, UserEntity user);
}
