package com.example.finanzas.dto.importacion;

import java.util.List;

/** @param avisos líneas del archivo que se han dejado fuera, con el motivo. */
public record LecturaCsvResponse(List<MovimientoLeidoResponse> movimientos, List<String> avisos) {
}
