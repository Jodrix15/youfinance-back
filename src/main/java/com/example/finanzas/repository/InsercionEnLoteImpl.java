package com.example.finanzas.repository;

import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.TransaccionEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Usa la misma conexión y transacción que JPA: si algo falla después, se deshace todo. */
@RequiredArgsConstructor
class InsercionEnLoteImpl implements InsercionEnLote {

    private static final int FILAS_POR_SENTENCIA = 500;

    private static final String INSERT = "INSERT INTO transaccion (user_id, tipo_movimiento, categoria_id, importe, "
            + "descripcion, fecha_transaccion, cuenta_id, transferencia_id, cuenta_contrapartida_id) VALUES ";
    private static final String FILA = "(?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbc;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void insertarEnLote(List<TransaccionEntity> transacciones) {
        for (int i = 0; i < transacciones.size(); i += FILAS_POR_SENTENCIA) {
            insertar(transacciones.subList(i, Math.min(i + FILAS_POR_SENTENCIA, transacciones.size())));
        }
    }

    private void insertar(List<TransaccionEntity> bloque) {
        List<Object> valores = new ArrayList<>();
        for (TransaccionEntity t : bloque) {
            CategoriaEntity categoria = t.getCategoria();
            CuentaEntity contrapartida = t.getCuentaContrapartida();
            valores.add(t.getUser().getId().toString());
            valores.add(t.getTipoMovimiento().name());
            valores.add(categoria != null ? categoria.getId() : null);
            valores.add(t.getImporte());
            valores.add(t.getDescripcion());
            valores.add(t.getFechaTransaccion());
            valores.add(t.getCuenta().getId());
            valores.add(t.getTransferenciaId());
            valores.add(contrapartida != null ? contrapartida.getId() : null);
        }
        jdbc.update(INSERT + String.join(", ", Collections.nCopies(bloque.size(), FILA)), valores.toArray());
    }
}
