package com.example.finanzas.service;

import com.example.finanzas.dto.gasto.ApuntarPagoDTO;
import com.example.finanzas.dto.gasto.CandidatoPagoResponse;
import com.example.finanzas.dto.gasto.SugerenciaPagoResponse;
import com.example.finanzas.model.UserEntity;

import java.time.YearMonth;
import java.util.List;

/** Qué movimiento paga cada mes de un recurrente. Nada se enlaza ni se crea sin que lo pida el usuario. */
public interface RecurrentePagoService {

    void apuntar(Long recurrenteId, ApuntarPagoDTO dto, UserEntity user);

    void enlazar(Long recurrenteId, YearMonth mes, Long transaccionId, UserEntity user);

    /**
     * Quita el enlace; el movimiento se queda.
     *
     * @param transaccionId solo ese movimiento, si el pago está partido en varios; null, todos.
     */
    void desenlazar(Long recurrenteId, YearMonth mes, Long transaccionId, UserEntity user);

    /** Gastos sin enlazar de esas fechas, primero los que más se parecen al pago. */
    List<CandidatoPagoResponse> candidatos(Long recurrenteId, YearMonth mes, UserEntity user);

    /** Para cada recurrente sin pagar ese mes, el gasto que más se le parece, si hay alguno. */
    List<SugerenciaPagoResponse> sugerencias(YearMonth mes, UserEntity user);
}
