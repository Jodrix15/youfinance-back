package com.example.finanzas.service;

import com.example.finanzas.dto.inversion.ActualizarInversionDTO;
import com.example.finanzas.dto.inversion.ClasificacionDTO;
import com.example.finanzas.dto.inversion.EvolucionRendimientoResponse;
import com.example.finanzas.dto.inversion.RendimientoResponse;
import com.example.finanzas.dto.inversion.CuentaInversionResponse;
import com.example.finanzas.dto.inversion.DistribucionCategoriaResponse;
import com.example.finanzas.dto.inversion.InversionDTO;
import com.example.finanzas.dto.inversion.OperacionInversionDTO;
import com.example.finanzas.dto.inversion.PreciosResponse;
import com.example.finanzas.dto.inversion.RendimientoMesResponse;
import com.example.finanzas.dto.inversion.RepartirInversionDTO;
import com.example.finanzas.dto.inversion.ResumenInversionResponse;
import com.example.finanzas.dto.inversion.RetiradaDTO;
import com.example.finanzas.dto.inversion.VariacionesResponse;
import com.example.finanzas.model.InversionEntity;
import com.example.finanzas.model.UserEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface InversionService {

    InversionEntity getInversionById(Long id, UserEntity user);

    List<InversionEntity> getAllInversiones(UserEntity user);

    BigDecimal getImporteTotal(UserEntity user);

    /** Como {@link #getImporteTotal}, sin las cuentas que no cuentan en el patrimonio. */
    BigDecimal getImporteEnPatrimonio(UserEntity user);

    /** Como {@link #getDistribucionPorCategoria}, sin las cuentas que no cuentan en el patrimonio. */
    List<DistribucionCategoriaResponse> getDistribucionEnPatrimonio(UserEntity user);

    BigDecimal getCapitalAportadoTotal(UserEntity user);

    BigDecimal getPlusvaliaTotal(UserEntity user);

    BigDecimal getPorcentajeTotal(UserEntity user);

    ResumenInversionResponse getResumen(UserEntity user);

    List<DistribucionCategoriaResponse> getDistribucionPorCategoria(UserEntity user);

    InversionEntity add(InversionDTO inversionDTO, UserEntity user);

    InversionEntity actualizar(Long id, ActualizarInversionDTO actualizarInversionDTO, UserEntity user);

    /** Compra o vende parte de una posición. Vacío si se ha vendido entera: la posición se borra. */
    Optional<InversionEntity> operar(Long id, OperacionInversionDTO dto, UserEntity user);

    /** @param cuentas cuentas que se miran (0 = sin cuenta); vacío = todas. */
    VariacionesResponse getVariaciones(PatrimonioService.Rango rango, Set<Long> cuentas, UserEntity user);

    PreciosResponse getPrecios(Long id, PatrimonioService.Rango rango, UserEntity user);

    InversionEntity asignarCuenta(Long id, Long cuentaId, UserEntity user);

    List<InversionEntity> repartir(Long id, RepartirInversionDTO dto, UserEntity user);

    void remove(Long id, UserEntity user);

    InversionEntity clasificar(Long id, ClasificacionDTO dto, UserEntity user);

    /**
     * @param cuentas como en {@link #getVariaciones}.
     * @param anio    del que se quiere el total; null = de todo.
     */
    RendimientoResponse getRendimiento(Set<Long> cuentas, Integer anio, UserEntity user);

    EvolucionRendimientoResponse getEvolucionRendimiento(PatrimonioService.Rango rango, Set<Long> cuentas, UserEntity user);

    // ── Cuentas de inversión ────────────────────────────────────────────────

    List<CuentaInversionResponse> getCuentasInversion(UserEntity user);

    CuentaInversionResponse getCuentaInversion(Long cuentaId, UserEntity user);

    List<RendimientoMesResponse> getRendimientosMensuales(Long cuentaId, UserEntity user);

    void retirar(Long cuentaId, RetiradaDTO retiradaDTO, UserEntity user);
}
