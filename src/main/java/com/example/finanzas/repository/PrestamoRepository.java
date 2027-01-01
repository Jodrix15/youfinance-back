package com.example.finanzas.repository;

import com.example.finanzas.model.PrestamoEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PrestamoRepository extends JpaRepository<PrestamoEntity, Long> {

    String CON_TODO = "select distinct p from PrestamoEntity p left join fetch p.transaccion "
            + "left join fetch p.cobros c left join fetch c.transaccion ";

    @Query(CON_TODO + "where p.user.id = :userId order by p.fecha desc, p.id desc")
    List<PrestamoEntity> delUsuario(@Param("userId") UUID userId);

    /** Los que salieron con alguno de estos gastos o volvieron con alguno de estos ingresos. */
    @Query(CON_TODO + "where p.transaccion.id in :ids or p.id in "
            + "(select x.prestamo.id from PrestamoCobroEntity x where x.transaccion.id in :ids) order by p.id")
    List<PrestamoEntity> deMovimientos(@Param("ids") Collection<Long> ids);

    List<PrestamoEntity> findByTransaccionId(Long transaccionId);

    /** El préstamo que devuelve este ingreso. */
    @Query("select c.prestamo from PrestamoCobroEntity c where c.transaccion.id = :transaccionId")
    Optional<PrestamoEntity> queDevuelve(@Param("transaccionId") Long transaccionId);
}
