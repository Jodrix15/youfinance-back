package com.example.finanzas.service.impl;

import com.example.finanzas.dto.inversion.PreciosResponse;
import com.example.finanzas.dto.inversion.VariacionesResponse;
import com.example.finanzas.model.InversionEntity;
import com.example.finanzas.model.InversionPrecioEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.repository.InversionPrecioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Precios que ha ido teniendo cada posición. Un día sin precio conocido es null, nunca 0. */
@Component
@RequiredArgsConstructor
public class HistorialPrecios {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private final InversionPrecioRepository repository;

    /**
     * Apunta el precio de un día. Si es más reciente que el que tenía la posición,
     * pasa a ser el suyo; si es de antes, solo queda en el historial.
     */
    void apuntar(InversionEntity inversion, LocalDate fecha, BigDecimal precio) {
        if (inversion.getPrecioFecha() == null || !fecha.isBefore(inversion.getPrecioFecha())) {
            inversion.setPrecio(precio);
            inversion.setPrecioFecha(fecha);
        }
        InversionPrecioEntity fila = repository.findByInversionIdAndFecha(inversion.getId(), fecha)
                .orElseGet(InversionPrecioEntity::new);
        fila.setInversion(inversion);
        fila.setFecha(fecha);
        fila.setPrecio(precio);
        repository.save(fila);
    }

    /** Pasa a ser el precio de la posición aunque tuviera uno más reciente, escrito a mano. */
    void sustituir(InversionEntity inversion, LocalDate fecha, BigDecimal precio) {
        repository.borrarDespuesDe(inversion.getId(), fecha);
        inversion.setPrecioFecha(null);
        apuntar(inversion, fecha, precio);
    }

    /** El precio de una compra o venta sirve de precio de ese día, si no había otro. */
    void apuntarSiFalta(InversionEntity inversion, LocalDate fecha, BigDecimal precio) {
        if (repository.findByInversionIdAndFecha(inversion.getId(), fecha).isEmpty()) {
            apuntar(inversion, fecha, precio);
        }
    }

    /** La posición nueva es el mismo activo: tiene los mismos precios. */
    void copiar(InversionEntity de, InversionEntity a) {
        for (InversionPrecioEntity p : repository.findByInversionIdOrderByFecha(de.getId())) {
            InversionPrecioEntity copia = new InversionPrecioEntity();
            copia.setInversion(a);
            copia.setFecha(p.getFecha());
            copia.setPrecio(p.getPrecio());
            repository.save(copia);
        }
    }

    void borrar(InversionEntity inversion) {
        repository.borrarDe(inversion.getId());
    }

    VariacionesResponse variaciones(UserEntity user, List<InversionEntity> posiciones, LocalDate inicio) {
        Map<Long, List<InversionPrecioEntity>> precios = repository.findByInversionUserIdOrderByFecha(user.getId())
                .stream().collect(Collectors.groupingBy(p -> p.getInversion().getId()));
        BigDecimal antes = BigDecimal.ZERO;
        BigDecimal ahora = BigDecimal.ZERO;
        List<VariacionesResponse.Variacion> lista = new ArrayList<>();
        for (InversionEntity i : posiciones) {
            InversionPrecioEntity base = i.tieneCantidad()
                    ? partida(precios.getOrDefault(i.getId(), List.of()), inicio) : null;
            // Sin un precio posterior no hay nada que comparar: no es un 0 %, no se sabe.
            if (base == null || !base.getFecha().isBefore(i.getPrecioFecha())) {
                continue;
            }
            LocalDate desde = base.getFecha().isBefore(inicio) ? inicio : base.getFecha();
            lista.add(new VariacionesResponse.Variacion(i.getId(), porcentaje(base.getPrecio(), i.getPrecio()), desde));
            antes = antes.add(i.getCantidad().multiply(base.getPrecio()));
            ahora = ahora.add(i.getCantidad().multiply(i.getPrecio()));
        }
        return new VariacionesResponse(inicio, antes.signum() == 0 ? null : porcentaje(antes, ahora), lista);
    }

    PreciosResponse serie(InversionEntity inversion, LocalDate inicio) {
        List<InversionPrecioEntity> filas = repository.findByInversionIdOrderByFecha(inversion.getId());
        List<LocalDate> fechas = new ArrayList<>();
        List<BigDecimal> precios = new ArrayList<>();
        for (LocalDate f = inicio; !f.isAfter(LocalDate.now()); f = f.plusDays(1)) {
            InversionPrecioEntity vigente = vigente(filas, f);
            fechas.add(f);
            precios.add(vigente == null ? null : vigente.getPrecio());
        }
        return new PreciosResponse(fechas, precios);
    }

    /** El precio que valía al empezar el periodo o, si no se sabía, el primero de dentro. */
    private static InversionPrecioEntity partida(List<InversionPrecioEntity> filas, LocalDate inicio) {
        InversionPrecioEntity vigente = vigente(filas, inicio);
        return vigente != null || filas.isEmpty() ? vigente : filas.get(0);
    }

    private static InversionPrecioEntity vigente(List<InversionPrecioEntity> filas, LocalDate fecha) {
        InversionPrecioEntity ultima = null;
        for (InversionPrecioEntity f : filas) {
            if (f.getFecha().isAfter(fecha)) {
                break;
            }
            ultima = f;
        }
        return ultima;
    }

    private static BigDecimal porcentaje(BigDecimal antes, BigDecimal ahora) {
        return ahora.subtract(antes).multiply(CIEN).divide(antes, 2, RoundingMode.HALF_UP);
    }
}
