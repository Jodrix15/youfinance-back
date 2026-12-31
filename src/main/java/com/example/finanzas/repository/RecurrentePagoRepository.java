package com.example.finanzas.repository;

import com.example.finanzas.model.Gastos.PagoRecurrente;
import com.example.finanzas.model.Gastos.RecurrentePagoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface RecurrentePagoRepository extends JpaRepository<RecurrentePagoEntity, Long> {

    String PAGO = "select new com.example.finanzas.model.Gastos.PagoRecurrente("
            + "g.id, g.nombre, p.mes, t.id, t.fechaTransaccion, t.importe, c.id, c.nombreCuenta, t.descripcion, p.parte) "
            + "from RecurrentePagoEntity p join p.gastoRecurrente g join p.transaccion t join t.cuenta c ";

    @Query(PAGO + "where g.user.id = :userId")
    List<PagoRecurrente> delUsuario(@Param("userId") UUID userId);

    @Query(PAGO + "where g.id = :recurrenteId")
    List<PagoRecurrente> delRecurrente(@Param("recurrenteId") Long recurrenteId);

    @Query(PAGO + "where t.id in :ids")
    List<PagoRecurrente> deMovimientos(@Param("ids") Collection<Long> ids);

    @Query("select p.transaccion.id from RecurrentePagoEntity p where p.transaccion.cuenta.id = :cuentaId")
    Set<Long> movimientosEnlazadosDeCuenta(@Param("cuentaId") Long cuentaId);

    Optional<RecurrentePagoEntity> findByTransaccionId(Long transaccionId);

    List<RecurrentePagoEntity> findByGastoRecurrenteIdAndMes(Long gastoRecurrenteId, LocalDate mes);
}
