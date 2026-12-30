package com.example.finanzas.service;

import com.example.finanzas.dto.importacion.ImportarMovimientosDTO;
import com.example.finanzas.dto.importacion.LecturaCsvResponse;
import com.example.finanzas.model.UserEntity;

public interface ImportacionService {

    /** Lee el archivo y lo compara con la cuenta. No guarda nada. */
    LecturaCsvResponse leer(Long cuentaId, byte[] archivo, UserEntity user);

    /** Guarda los movimientos ya revisados: o entran todos o no entra ninguno. */
    int importar(Long cuentaId, ImportarMovimientosDTO dto, UserEntity user);
}
