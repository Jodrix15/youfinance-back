package com.example.finanzas.service.impl;

import com.example.finanzas.dto.inversion.PreciosAutomaticosResponse;
import com.example.finanzas.dto.inversion.PreciosAutomaticosResponse.Motivo;
import com.example.finanzas.dto.inversion.PreciosAutomaticosResponse.SinPrecio;
import com.example.finanzas.model.InversionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.repository.InversionRepository;
import com.example.finanzas.service.impl.EodhdPrecios.Cotizacion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Pone el último cierre a las posiciones con cantidad e ISIN de UN solo usuario
 * ({@code PRECIOS_USUARIO}): el plan del proveedor prohíbe enseñar sus datos a otros.
 *
 * <p>Se pide al abrir Inversiones y no a una hora fija, porque el servidor puede estar
 * parado. Un precio a mano del mismo día o posterior al cierre no se pisa nunca.
 */
@Component
public class PreciosAutomaticos {

    private static final Logger log = LoggerFactory.getLogger(PreciosAutomaticos.class);
    private static final Duration ESPERA_TRAS_FALLO = Duration.ofHours(1);
    /** Un cambio mayor suele ser un ISIN equivocado o unas unidades distintas: no se aplica solo. */
    private static final BigDecimal CAMBIO_MAXIMO = BigDecimal.valueOf(2);

    private final EodhdPrecios proveedor;
    private final InversionRepository repository;
    private final HistorialPrecios precios;
    private final HistorialInversiones historial;
    private final TransactionTemplate transaccion;
    private final String usuario;
    private final int consultasAlDia;

    /** Lo preguntado hoy, para no repetirlo. Si el servidor se reinicia, se pregunta otra vez. */
    private final Map<String, List<Cotizacion>> deHoy = new HashMap<>();
    private LocalDate dia;
    private Instant noAntesDe = Instant.MIN;

    public PreciosAutomaticos(EodhdPrecios proveedor, InversionRepository repository, HistorialPrecios precios,
                              HistorialInversiones historial, TransactionTemplate transaccion,
                              @Value("${PRECIOS_USUARIO:}") String usuario,
                              @Value("${PRECIOS_CONSULTAS_AL_DIA:20}") int consultasAlDia) {
        this.proveedor = proveedor;
        this.repository = repository;
        this.precios = precios;
        this.historial = historial;
        this.transaccion = transaccion;
        this.usuario = usuario.trim();
        this.consultasAlDia = consultasAlDia;
    }

    public synchronized PreciosAutomaticosResponse actualizar(UserEntity user) {
        if (usuario.isEmpty() || !usuario.equals(user.getUsername()) || !proveedor.configurado()) {
            return new PreciosAutomaticosResponse(false, 0, true, List.of());
        }
        LocalDate hoy = LocalDate.now();
        if (!hoy.equals(dia)) {
            deHoy.clear();
            dia = hoy;
        }
        // Las consultas van fuera de la transacción: la base de datos no espera a internet.
        boolean disponible = preguntar(user, hoy);
        return transaccion.execute(t -> aplicar(user, hoy, disponible));
    }

    /** false si se ha quedado algo sin preguntar. */
    private boolean preguntar(UserEntity user, LocalDate hoy) {
        LocalDate ultimoCierre = ultimoCierre(hoy);
        for (InversionEntity i : conCantidad(user)) {
            String isin = isin(i);
            if (isin == null || deHoy.containsKey(isin) || !i.getPrecioFecha().isBefore(ultimoCierre)) {
                continue;
            }
            if (deHoy.size() >= consultasAlDia || Instant.now().isBefore(noAntesDe)) {
                return false;
            }
            try {
                deHoy.put(isin, proveedor.buscar(isin));
            } catch (RestClientException e) {
                // Sin el mensaje ni la traza: podrían llevar la URL, que tiene la clave.
                log.warn("El proveedor de precios no ha respondido bien ({})", e.getClass().getSimpleName());
                noAntesDe = Instant.now().plus(ESPERA_TRAS_FALLO);
                return false;
            }
        }
        return true;
    }

    private PreciosAutomaticosResponse aplicar(UserEntity user, LocalDate hoy, boolean disponible) {
        int actualizadas = 0;
        List<SinPrecio> sinPrecio = new ArrayList<>();
        for (InversionEntity i : conCantidad(user)) {
            String isin = isin(i);
            if (isin == null) {
                sinPrecio.add(new SinPrecio(i.getId(), Motivo.SIN_ISIN));
                continue;
            }
            if (!deHoy.containsKey(isin)) {
                continue;
            }
            List<Cotizacion> validas = deHoy.get(isin).stream()
                    .filter(c -> isin.equalsIgnoreCase(c.isin()) && c.cierre() != null && c.cierre().signum() > 0
                            && c.fecha() != null && !c.fecha().isAfter(hoy))
                    .toList();
            Optional<Cotizacion> elegida = elegir(validas, user.getMoneda().name());
            if (elegida.isEmpty()) {
                sinPrecio.add(new SinPrecio(i.getId(), validas.isEmpty() ? Motivo.NO_ENCONTRADO : Motivo.OTRA_DIVISA));
                continue;
            }
            Cotizacion c = elegida.get();
            if (!c.fecha().isAfter(i.getPrecioFecha())) {
                continue;
            }
            if (muyDistinto(c.cierre(), i.getPrecio())) {
                sinPrecio.add(new SinPrecio(i.getId(), Motivo.MUY_DISTINTO));
                continue;
            }
            precios.apuntar(i, c.fecha(), c.cierre().setScale(8, RoundingMode.HALF_UP));
            i.valorarPorPrecio();
            repository.save(i);
            actualizadas++;
        }
        if (actualizadas > 0) {
            historial.registrarHoy(user);
        }
        return new PreciosAutomaticosResponse(true, actualizadas, disponible, sinPrecio);
    }

    /** Solo en la moneda del usuario, que no se convierte nada. El más reciente y, si empatan, siempre el mismo mercado. */
    private static Optional<Cotizacion> elegir(List<Cotizacion> validas, String moneda) {
        return validas.stream()
                .filter(c -> moneda.equals(c.divisa()))
                .min(Comparator.comparing(Cotizacion::fecha, Comparator.reverseOrder())
                        .thenComparing(c -> !Boolean.TRUE.equals(c.principal()))
                        .thenComparing(c -> String.valueOf(c.mercado())));
    }

    private static boolean muyDistinto(BigDecimal nuevo, BigDecimal actual) {
        return nuevo.compareTo(actual.multiply(CAMBIO_MAXIMO)) > 0 || nuevo.multiply(CAMBIO_MAXIMO).compareTo(actual) < 0;
    }

    private List<InversionEntity> conCantidad(UserEntity user) {
        return repository.findByUserId(user.getId()).stream()
                .filter(i -> i.tieneCantidad() && i.getPrecio() != null && i.getPrecioFecha() != null)
                .sorted(Comparator.comparing(InversionEntity::getPrecioFecha).thenComparing(InversionEntity::getId))
                .toList();
    }

    private static String isin(InversionEntity i) {
        String codigo = i.getCodigo() == null ? "" : i.getCodigo().trim().toUpperCase();
        return codigo.matches("[A-Z]{2}[A-Z0-9]{9}[0-9]") ? codigo : null;
    }

    /** El último día laborable anterior a hoy: de antes de ese cierre no puede haber nada nuevo. */
    private static LocalDate ultimoCierre(LocalDate hoy) {
        LocalDate d = hoy.minusDays(1);
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            d = d.minusDays(1);
        }
        return d;
    }
}
