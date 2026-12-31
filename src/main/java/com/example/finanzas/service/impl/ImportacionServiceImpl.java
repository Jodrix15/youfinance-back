package com.example.finanzas.service.impl;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.importacion.ImportarMovimientosDTO;
import com.example.finanzas.dto.importacion.LecturaCsvResponse;
import com.example.finanzas.dto.importacion.MovimientoLeidoResponse;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.service.CuentaService;
import com.example.finanzas.service.CuentaService.NuevaTransaccion;
import com.example.finanzas.service.ImportacionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ImportacionServiceImpl implements ImportacionService {

    /** Un traspaso puede llegar a la otra cuenta unos días después de salir. */
    private static final int DIAS_MARGEN_TRANSFERENCIA = 3;

    private final CuentaService cuentaService;

    @Override
    @Transactional(readOnly = true)
    public LecturaCsvResponse leer(Long cuentaId, byte[] archivo, UserEntity user) {
        // Antes de leer nada: comprueba que la cuenta existe y es del usuario.
        List<TransaccionEntity> pendientes = new ArrayList<>(cuentaService.getAllTransacciones(cuentaId, user));
        LectorCsv.Lectura lectura = LectorCsv.leer(archivo, user.getMoneda());

        // Dos pasadas: las coincidencias exactas eligen antes que las de fecha cercana.
        List<LectorCsv.Movimiento> leidos = lectura.movimientos();
        boolean[] repetido = new boolean[leidos.size()];
        for (int margen : new int[]{0, DIAS_MARGEN_TRANSFERENCIA}) {
            for (int i = 0; i < repetido.length; i++) {
                if (!repetido[i]) {
                    repetido[i] = consumirCoincidencia(leidos.get(i), pendientes, margen);
                }
            }
        }

        List<MovimientoLeidoResponse> movimientos = new ArrayList<>();
        for (int i = 0; i < repetido.length; i++) {
            LectorCsv.Movimiento m = leidos.get(i);
            movimientos.add(new MovimientoLeidoResponse(
                    m.linea(), m.fecha(), m.descripcion(), m.importe(), repetido[i]));
        }
        return new LecturaCsvResponse(movimientos, lectura.avisos());
    }

    /**
     * Cada movimiento guardado justifica un solo repetido: con un café ya
     * apuntado y dos iguales en el archivo, solo se marca uno.
     */
    private static boolean consumirCoincidencia(LectorCsv.Movimiento leido, List<TransaccionEntity> pendientes,
                                                int margen) {
        TransaccionEntity coincidencia = pendientes.stream()
                .filter(t -> t.getFechaTransaccion() != null)
                .filter(t -> t.getImporte().compareTo(leido.importe()) == 0)
                .filter(t -> dias(t, leido.fecha()) <= (t.esTransferencia() ? margen : 0))
                .min(Comparator.comparingLong(t -> dias(t, leido.fecha())))
                .orElse(null);
        return coincidencia != null && pendientes.remove(coincidencia);
    }

    private static long dias(TransaccionEntity t, LocalDate fecha) {
        return Math.abs(ChronoUnit.DAYS.between(t.getFechaTransaccion(), fecha));
    }

    @Override
    @Transactional
    public int importar(Long cuentaId, ImportarMovimientosDTO dto, UserEntity user) {
        cuentaService.addTransacciones(
                dto.movimientos().stream().map(linea -> convertir(cuentaId, linea)).toList(), user);
        return dto.movimientos().size();
    }

    /** Las reglas de cuentas y categorías son las mismas que al apuntar a mano: las aplica CuentaService. */
    private static NuevaTransaccion convertir(Long cuentaId, ImportarMovimientosDTO.Linea linea) {
        if (linea.importe().signum() == 0) {
            throw new IllegalArgumentException("El importe no puede ser cero");
        }
        if ((linea.categoriaId() == null) == (linea.otraCuentaId() == null)) {
            throw new IllegalArgumentException("Cada movimiento necesita una categoría o la otra cuenta del traspaso");
        }
        boolean entra = linea.importe().signum() > 0;
        BigDecimal magnitud = linea.importe().abs();

        if (linea.otraCuentaId() != null) {
            // Una transferencia se crea siempre desde la cuenta de la que sale el dinero.
            Long origen = entra ? linea.otraCuentaId() : cuentaId;
            Long destino = entra ? cuentaId : linea.otraCuentaId();
            return new NuevaTransaccion(origen, new TransaccionDTO(TipoMovimientoEnum.TRANSFERENCIA,
                    null, destino, magnitud, linea.descripcion(), linea.fecha()));
        }
        return new NuevaTransaccion(cuentaId, new TransaccionDTO(
                entra ? TipoMovimientoEnum.INGRESO : TipoMovimientoEnum.GASTO,
                linea.categoriaId(), null, magnitud, linea.descripcion(), linea.fecha()));
    }
}
