package com.example.finanzas.service.impl;

import com.example.finanzas.dto.inversion.PrecioEncontradoResponse;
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
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Precio automático (último cierre de un ISIN) para UN solo usuario
 * ({@code PRECIOS_USUARIO}): el plan del proveedor prohíbe enseñar sus datos a otros.
 *
 * <p>Se pide al abrir Inversiones y no a una hora fija, porque el servidor puede estar
 * parado. Solo toca las posiciones en las que se ha elegido
 * «Precio automático»; las demás siguen a mano.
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

    /** Si este usuario puede elegir «Precio automático». */
    public boolean activo(UserEntity user) {
        return !usuario.isEmpty() && usuario.equals(user.getUsername()) && proveedor.configurado();
    }

    /** Pone el último cierre a las posiciones que lo tienen elegido. */
    public synchronized PreciosAutomaticosResponse actualizar(UserEntity user) {
        if (!activo(user)) {
            return new PreciosAutomaticosResponse(false, 0, true, List.of());
        }
        // Las consultas van fuera de la transacción: la base de datos no espera a internet.
        LocalDate hoy = LocalDate.now();
        LocalDate ultimoCierre = ultimoCierre(hoy);
        boolean disponible = true;
        for (InversionEntity i : automaticas(user)) {
            if (i.getPrecioFecha().isBefore(ultimoCierre) && !preguntar(i.getCodigo())) {
                disponible = false;
                break;
            }
        }
        boolean todas = disponible;
        return transaccion.execute(t -> aplicar(user, todas));
    }

    /** El último cierre de un ISIN, o por qué no hay. */
    public synchronized PrecioEncontradoResponse buscar(String codigo, UserEntity user) {
        String isin = codigo == null ? "" : codigo.trim().toUpperCase(Locale.ROOT);
        if (!activo(user)) {
            return new PrecioEncontradoResponse(null, null, Motivo.NO_DISPONIBLE);
        }
        if (!isin.matches("[A-Z]{2}[A-Z0-9]{9}[0-9]")) {
            return new PrecioEncontradoResponse(null, null, Motivo.NO_ENCONTRADO);
        }
        if (!preguntar(isin)) {
            return new PrecioEncontradoResponse(null, null, Motivo.NO_DISPONIBLE);
        }
        List<Cotizacion> validas = validas(isin);
        return elegir(validas, user.getMoneda().name())
                .map(c -> new PrecioEncontradoResponse(c.cierre(), c.fecha(), null))
                .orElseGet(() -> new PrecioEncontradoResponse(null, null,
                        validas.isEmpty() ? Motivo.NO_ENCONTRADO : Motivo.OTRA_DIVISA));
    }

    /** Para guardar una posición con precio automático: sin cierre no se puede. */
    Cotizacion exigir(String codigo, UserEntity user) {
        PrecioEncontradoResponse r = buscar(codigo, user);
        if (r.precio() == null) {
            throw new IllegalArgumentException("No hay precio para ese código. Prueba otro o elige «Precio a mano»");
        }
        return new Cotizacion(null, null, codigo, null, r.precio(), r.fecha());
    }

    /** Deja en {@link #deHoy} lo que diga el proveedor. false si hoy no se puede preguntar. */
    private boolean preguntar(String isin) {
        LocalDate hoy = LocalDate.now();
        if (!hoy.equals(dia)) {
            deHoy.clear();
            dia = hoy;
        }
        if (deHoy.containsKey(isin)) {
            return true;
        }
        if (deHoy.size() >= consultasAlDia || Instant.now().isBefore(noAntesDe)) {
            return false;
        }
        try {
            deHoy.put(isin, proveedor.buscar(isin));
            return true;
        } catch (RestClientException e) {
            // Sin el mensaje ni la traza: podrían llevar la URL, que tiene la clave.
            log.warn("El proveedor de precios no ha respondido bien ({})", e.getClass().getSimpleName());
            noAntesDe = Instant.now().plus(ESPERA_TRAS_FALLO);
            return false;
        }
    }

    private PreciosAutomaticosResponse aplicar(UserEntity user, boolean disponible) {
        int actualizadas = 0;
        List<SinPrecio> sinPrecio = new ArrayList<>();
        for (InversionEntity i : automaticas(user)) {
            if (!deHoy.containsKey(i.getCodigo())) {
                continue;
            }
            List<Cotizacion> validas = validas(i.getCodigo());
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
            precios.apuntar(i, c.fecha(), c.cierre());
            i.valorarPorPrecio();
            repository.save(i);
            actualizadas++;
        }
        if (actualizadas > 0) {
            historial.registrarHoy(user);
        }
        return new PreciosAutomaticosResponse(true, actualizadas, disponible, sinPrecio);
    }

    /** El buscador también devuelve parecidos: solo vale el mismo ISIN, con cierre y fecha. */
    private List<Cotizacion> validas(String isin) {
        return deHoy.get(isin).stream()
                .filter(c -> isin.equalsIgnoreCase(c.isin()) && c.cierre() != null && c.cierre().signum() > 0
                        && c.fecha() != null && !c.fecha().isAfter(LocalDate.now()))
                .map(c -> new Cotizacion(c.mercado(), c.divisa(), c.isin(), c.principal(),
                        c.cierre().setScale(8, RoundingMode.HALF_UP), c.fecha()))
                .filter(c -> c.cierre().signum() > 0)
                .toList();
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

    private List<InversionEntity> automaticas(UserEntity user) {
        return repository.findByUserId(user.getId()).stream()
                .filter(i -> i.isPrecioAutomatico() && i.tieneCantidad() && i.getCodigo() != null)
                .sorted(Comparator.comparing(InversionEntity::getPrecioFecha).thenComparing(InversionEntity::getId))
                .toList();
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
