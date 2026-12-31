package com.example.finanzas.service.impl;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.importacion.ImportarMovimientosDTO;
import com.example.finanzas.dto.importacion.LecturaCsvResponse;
import com.example.finanzas.dto.importacion.MovimientoLeidoResponse;
import com.example.finanzas.model.HuchaEntity;
import com.example.finanzas.model.HuchaMovimientoEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.HuchaMovimientoRepository;
import com.example.finanzas.repository.RecurrentePagoRepository;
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
import java.util.stream.Stream;
import java.util.Objects;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ImportacionServiceImpl implements ImportacionService {

    /**
     * Un traspaso puede llegar a la otra cuenta unos días después de salir, y el
     * pago de un recurrente suele apuntarse antes de que el banco lo cargue.
     */
    private static final int DIAS_MARGEN = 3;

    private final CuentaService cuentaService;
    private final RecurrentePagoRepository pagoRepository;
    private final HuchaMovimientoRepository huchaMovimientoRepository;
    private final FondosHuchas fondosHuchas;

    @Override
    @Transactional(readOnly = true)
    public LecturaCsvResponse leer(Long cuentaId, byte[] archivo, UserEntity user) {
        // Antes de leer nada: comprueba que la cuenta existe y es del usuario.
        List<TransaccionEntity> pendientes = new ArrayList<>(cuentaService.getAllTransacciones(cuentaId, user));
        Set<Long> pagosDeRecurrentes = pagoRepository.movimientosEnlazadosDeCuenta(cuentaId);
        List<HuchaMovimientoEntity> deHuchas = new ArrayList<>(huchaMovimientoRepository.deExtracto(cuentaId));
        LectorCsv.Lectura lectura = LectorCsv.leer(archivo, user.getMoneda());

        // Dos pasadas: las coincidencias exactas eligen antes que las de fecha cercana.
        List<LectorCsv.Movimiento> leidos = lectura.movimientos();
        boolean[] repetido = new boolean[leidos.size()];
        for (int margen : new int[]{0, DIAS_MARGEN}) {
            for (int i = 0; i < repetido.length; i++) {
                if (!repetido[i]) {
                    repetido[i] = consumirCoincidencia(leidos.get(i), pendientes, pagosDeRecurrentes, margen)
                            || consumirDeHucha(leidos.get(i), deHuchas, margen);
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
                                                Set<Long> pagosDeRecurrentes, int margen) {
        TransaccionEntity coincidencia = pendientes.stream()
                .filter(t -> t.getFechaTransaccion() != null)
                .filter(t -> t.getImporte().compareTo(leido.importe()) == 0)
                .filter(t -> dias(t, leido.fecha())
                        <= (t.esTransferencia() || pagosDeRecurrentes.contains(t.getId()) ? margen : 0))
                .min(Comparator.comparingLong(t -> dias(t, leido.fecha())))
                .orElse(null);
        return coincidencia != null && pendientes.remove(coincidencia);
    }

    /**
     * Lo que entra en una hucha sale en el extracto restando, y al revés. Pero el banco puede traer
     * la línea de la propia hucha, con el signo contrario: se reconoce por la descripción con que se importó.
     */
    private static boolean consumirDeHucha(LectorCsv.Movimiento leido, List<HuchaMovimientoEntity> pendientes, int margen) {
        return pendientes.stream()
                .filter(m -> m.getImporte().negate().compareTo(leido.importe()) == 0
                        || m.getImporte().compareTo(leido.importe()) == 0
                        && m.getDescripcion() != null && m.getDescripcion().equals(leido.descripcion()))
                .filter(m -> dias(m.getFecha(), leido.fecha()) <= margen)
                .min(Comparator.comparingLong(m -> dias(m.getFecha(), leido.fecha())))
                .map(pendientes::remove)
                .orElse(false);
    }

    private static long dias(TransaccionEntity t, LocalDate fecha) {
        return dias(t.getFechaTransaccion(), fecha);
    }

    private static long dias(LocalDate una, LocalDate otra) {
        return Math.abs(ChronoUnit.DAYS.between(una, otra));
    }

    @Override
    @Transactional
    public int importar(Long cuentaId, ImportarMovimientosDTO dto, UserEntity user) {
        List<ImportarMovimientosDTO.Linea> deHuchas = dto.movimientos().stream().filter(l -> l.huchaId() != null).toList();
        List<NuevaTransaccion> nuevas = dto.movimientos().stream()
                .filter(l -> l.huchaId() == null).map(l -> convertir(cuentaId, l)).toList();
        if (!nuevas.isEmpty()) {
            cuentaService.addTransacciones(nuevas, user);
        }
        moverEntreHuchas(cuentaId, deHuchas, user);
        return dto.movimientos().size();
    }

    /**
     * Una línea que va a una hucha o viene de ella no cambia el saldo de la cuenta:
     * el dinero sigue dentro. Con cargo entra en la hucha; con abono, sale.
     */
    private void moverEntreHuchas(Long cuentaId, List<ImportarMovimientosDTO.Linea> lineas, UserEntity user) {
        Map<Long, HuchaEntity> huchas = new HashMap<>();
        Map<Long, BigDecimal> entra = new HashMap<>();
        for (ImportarMovimientosDTO.Linea linea : lineas) {
            exigirUnDestino(linea);
            huchas.computeIfAbsent(linea.huchaId(), id -> fondosHuchas.cargarParaMover(id, cuentaId, user));
            entra.merge(linea.huchaId(), linea.importe().negate(), BigDecimal::add);
        }
        // Con el total de cada hucha: en el archivo puede salir antes de haber entrado.
        entra.forEach((id, total) -> {
            if (total.signum() < 0) {
                fondosHuchas.exigirQueHaya(huchas.get(id), total.negate());
            }
        });
        huchaMovimientoRepository.saveAll(lineas.stream().map(linea -> {
            HuchaMovimientoEntity m = new HuchaMovimientoEntity(huchas.get(linea.huchaId()), linea.fecha(),
                    linea.importe().negate(), HuchaMovimientoEntity.Origen.IMPORTADO);
            m.setDescripcion(linea.descripcion());
            m.setEnPresupuesto(true);
            return m;
        }).toList());
    }

    private static void exigirUnDestino(ImportarMovimientosDTO.Linea linea) {
        if (linea.importe().signum() == 0) {
            throw new IllegalArgumentException("El importe no puede ser cero");
        }
        if (Stream.of(linea.categoriaId(), linea.otraCuentaId(), linea.huchaId()).filter(Objects::nonNull).count() != 1) {
            throw new IllegalArgumentException(
                    "Cada movimiento necesita una sola cosa: una categoría, la otra cuenta del traspaso o una hucha");
        }
    }

    /** Las reglas de cuentas y categorías son las mismas que al apuntar a mano: las aplica CuentaService. */
    private static NuevaTransaccion convertir(Long cuentaId, ImportarMovimientosDTO.Linea linea) {
        exigirUnDestino(linea);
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
