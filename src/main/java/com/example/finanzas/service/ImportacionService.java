package com.example.finanzas.service;

import com.example.finanzas.dto.importacion.ImportarCuentasDTO;
import com.example.finanzas.dto.importacion.ImportarMovimientosDTO;
import com.example.finanzas.dto.importacion.LecturaCsvResponse;
import com.example.finanzas.model.UserEntity;

public interface ImportacionService {

    /**
     * Lee el archivo y lo compara con la cuenta y con lo apuntado en las demás. No guarda nada.
     */
    LecturaCsvResponse leer(Long cuentaId, byte[] archivo, UserEntity user);

    /** Guarda los movimientos ya revisados: o entran todos o no entra ninguno. */
    int importar(Long cuentaId, ImportarMovimientosDTO dto, UserEntity user);

    /** Varias cuentas a la vez, con las huchas que haya que crear: o entra todo o no entra nada. */
    int importar(ImportarCuentasDTO dto, UserEntity user);

    /** Ese texto deja de proponer una transferencia. */
    void olvidar(Long cuentaId, Long recordadaId, UserEntity user);
}
