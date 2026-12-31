package com.example.finanzas.service;

import com.example.finanzas.dto.Deuda.DeudaDTO;
import com.example.finanzas.dto.Deuda.PagoDeudaDTO;
import com.example.finanzas.dto.Deuda.ResumenDeudaResponse;
import com.example.finanzas.model.DeudaCambioEntity;
import com.example.finanzas.model.DeudaEntity;
import com.example.finanzas.model.UserEntity;

import java.math.BigDecimal;
import java.util.List;

public interface DeudaService {

    DeudaEntity getDeuda(Long id, UserEntity user);

    List<DeudaEntity> getAllDeudas(UserEntity user);

    DeudaEntity crear(DeudaDTO deudaDTO, UserEntity user);

    DeudaEntity update(Long id, DeudaDTO deudaDTO, UserEntity user);

    /**
     * Paga parte de una deuda desde una cuenta: crea el gasto en la cuenta y suma
     * el importe a lo pagado, todo o nada. No puede superar lo pendiente.
     */
    DeudaEntity pagar(Long id, PagoDeudaDTO pago, UserEntity user);

    /** Pagos y ajustes de una deuda, del más reciente al más antiguo. */
    List<DeudaCambioEntity> getCambios(Long id, UserEntity user);

    BigDecimal getImporteTotal(UserEntity user);

    /** Suma de lo que queda por pagar (total con intereses - pagado) de todas las deudas. */
    BigDecimal getPendienteTotal(UserEntity user);

    ResumenDeudaResponse getResumen(UserEntity user);

    void remove(Long id, UserEntity user);
}
