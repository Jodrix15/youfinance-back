package com.example.finanzas.service;

import com.example.finanzas.dto.cuenta.CuentaDTO;
import com.example.finanzas.dto.cuenta.ResumenCuentaResponse;
import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.movimiento.EditarMovimientosDTO;
import com.example.finanzas.dto.movimiento.PartirMovimientoDTO;
import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface CuentaService {

    CuentaEntity getCuenta(Long id, UserEntity user);

    List<CuentaEntity> getAllCuentas(UserEntity user);

    BigDecimal getImporteTotal(UserEntity user);

    ResumenCuentaResponse getResumen(UserEntity user, Integer anio, Integer mes);

    CuentaEntity addCuenta(UserEntity user, CuentaDTO cuentaDTO);

    CuentaEntity updateCuenta(Long id, CuentaDTO cuentaDTO, UserEntity user);

    /** Cierra la cuenta y pasa lo que quede a {@code destinoId} (obligatorio si el saldo no es 0). */
    CuentaEntity cerrar(Long id, Long destinoId, UserEntity user);

    CuentaEntity reabrir(Long id, UserEntity user);

    void deleteCuenta(Long id, UserEntity user);

    List<TransaccionEntity> getAllTransacciones(Long cuentaId, UserEntity user);

    TransaccionEntity getTransaccion(Long cuentaId, Long transaccionId, UserEntity user);

    TransaccionEntity addTransaccionToCuenta(Long cuentaId, TransaccionDTO transaccionDTO, UserEntity user);

    /**
     * Un préstamo que sale de una cuenta corriente o que vuelve a ella. No lleva categoría: no es
     * un gasto ni un ingreso del usuario.
     */
    TransaccionEntity apuntarSinCategoria(Long cuentaId, TipoMovimientoEnum tipo, BigDecimal importe,
                                          String descripcion, LocalDate fecha, UserEntity user);

    /** Movimiento por crear, desde la cuenta indicada. */
    record NuevaTransaccion(Long cuentaId, TransaccionDTO datos) {
    }

    /** Como {@link #addTransaccionToCuenta} para muchos a la vez: o se crean todos o ninguno. */
    void addTransacciones(List<NuevaTransaccion> nuevas, UserEntity user);

    TransaccionEntity updateTransaccion(Long cuentaId, Long transaccionId, TransaccionDTO transaccionDTO, UserEntity user);

    void deleteTransaccion(Long cuentaId, Long transaccionId, UserEntity user);

    /** Cambia varios movimientos a la vez: o se cambian todos o ninguno. */
    void editarMovimientos(EditarMovimientosDTO cambios, UserEntity user);

    /** Borra varios movimientos a la vez: o se borran todos o ninguno. */
    void borrarMovimientos(List<Long> ids, UserEntity user);

    /** Cambia un gasto o un ingreso por varios que suman lo mismo, cada uno con su categoría. */
    void partirMovimiento(Long id, List<PartirMovimientoDTO.Parte> partes, UserEntity user);
}
