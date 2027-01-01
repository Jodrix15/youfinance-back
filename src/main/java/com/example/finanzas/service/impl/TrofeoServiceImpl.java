package com.example.finanzas.service.impl;

import com.example.finanzas.dto.rango.RangoResponse;
import com.example.finanzas.dto.trofeo.AvisosVistosDTO;
import com.example.finanzas.dto.trofeo.TrofeosResponse;
import com.example.finanzas.dto.trofeo.TrofeosResponse.*;
import com.example.finanzas.model.RangoUsuarioEntity;
import com.example.finanzas.model.TrofeoUsuarioEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.trofeo.PistaEnum;
import com.example.finanzas.model.trofeo.RangoEnum;
import com.example.finanzas.model.trofeo.Trofeo;
import com.example.finanzas.repository.RangoUsuarioRepository;
import com.example.finanzas.repository.TrofeoUsuarioRepository;
import com.example.finanzas.service.TrofeoService;
import com.example.finanzas.service.impl.CalculoTrofeos.Datos;
import com.example.finanzas.service.impl.CalculoTrofeos.Guardado;
import com.example.finanzas.service.impl.CalculoTrofeos.Resultado;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrofeoServiceImpl implements TrofeoService {

    private final DatosDeTrofeos datos;
    private final TrofeoUsuarioRepository trofeos;
    private final RangoUsuarioRepository rangos;

    private record Calculado(Datos datos, Resultado resultado, Map<String, TrofeoUsuarioEntity> guardados,
                             RangoUsuarioEntity rango) {
    }

    private Calculado calcular(UserEntity user, LocalDate hoy) {
        Map<String, TrofeoUsuarioEntity> guardados = trofeos.findByUserId(user.getId()).stream()
                .collect(Collectors.toMap(TrofeoUsuarioEntity::getCodigo, t -> t));
        RangoUsuarioEntity rango = rangos.findById(user.getId()).orElse(null);
        Map<String, Guardado> antes = new HashMap<>();
        guardados.forEach((codigo, t) -> antes.put(codigo, new Guardado(t.getFecha(), t.getBajoDesde())));
        Datos d = datos.reunir(user, antes, rango, hoy);
        return new Calculado(d, CalculoTrofeos.calcular(d), guardados, rango);
    }

    @Override
    @Transactional
    public TrofeosResponse getTrofeos(UserEntity user) {
        LocalDate hoy = LocalDate.now();
        Calculado c = calcular(user, hoy);
        Resultado r = c.resultado();
        if (c.rango() == null || !c.guardados().keySet().containsAll(r.fechas().keySet())) {
            rangos.esperarTurno(user.getId().toString());
        }
        List<String> sinVer = new ArrayList<>();
        for (Trofeo t : PistaEnum.todos().toList()) {
            LocalDate fecha = r.fechas().get(t.codigo());
            if (fecha == null) {
                continue;
            }
            TrofeoUsuarioEntity ya = c.guardados().get(t.codigo());
            if (ya == null) {
                trofeos.conseguir(user.getId().toString(), t.codigo(), fecha);
            } else {
                ya.setFecha(fecha);
                actualizarMargen(ya, t, r, hoy);
            }
            if (ya == null || !ya.isVisto()) {
                sinVer.add(t.codigo());
            }
        }
        RangoUsuarioEntity rango = c.rango();
        boolean primeraVez = rango != null ? rango.isPrimeraVez() : !r.fechas().isEmpty();
        int visto = rango != null ? rango.getVisto() : c.datos().inicial();
        int mejor = r.mejor();
        YearMonth mejorMes = r.mejorMes();
        if (rango == null) {
            rangos.empezar(user.getId().toString(), c.datos().inicial(), c.datos().inicialMes().atDay(1),
                    mejor, mejorMes.atDay(1), primeraVez);
        } else if (mejor > rango.getMejor()) {
            rango.setMejor(mejor);
            rango.setMejorMes(mejorMes.atDay(1));
        } else {
            mejor = rango.getMejor();
            mejorMes = YearMonth.from(rango.getMejorMes());
        }
        return new TrofeosResponse(r.fechas().size(), (int) PistaEnum.todos().count(),
                YearMonth.from(hoy).minusMonths(1), respuesta(r),
                new Mejor(mejor, RangoEnum.deNivel(mejor).getNombre(), mejorMes),
                Arrays.stream(RangoEnum.values())
                        .map(x -> new Rango(x.getNivel(), x.getNombre(), x.getXpMinimo())).toList(),
                Arrays.stream(PistaEnum.values()).map(p -> pista(p, r)).toList(),
                new Avisos(primeraVez, sinVer, Math.min(visto, r.nivel()), r.nivel()));
    }

    /** Solo lo usa la diversificación, que no se puede recalcular hacia atrás. */
    private static void actualizarMargen(TrofeoUsuarioEntity ya, Trofeo t, Resultado r, LocalDate hoy) {
        if (PistaEnum.DIVERSIFICACION.trofeos().contains(t)) {
            if (r.estados().get(t.codigo()) == Estado.CONSEGUIDO) {
                ya.setBajoDesde(null);
            } else if (ya.getBajoDesde() == null) {
                ya.setBajoDesde(hoy);
            }
        }
    }

    private static Pista pista(PistaEnum p, Resultado r) {
        return new Pista(p.name(), p.esViva(), r.actuales().get(p), r.mesesFaltan().getOrDefault(p, 0),
                p.trofeos().stream().map(t -> new Uno(t.codigo(), t.objetivo(), t.metal(), t.metal().xp(), t.vivo(),
                        r.fechas().get(t.codigo()), r.estados().get(t.codigo()))).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public RangoResponse getRango(UserEntity user) {
        return respuesta(calcular(user, LocalDate.now()).resultado());
    }

    /** Con el margen de un nivel por mes puede haber menos puntos que los del rango: entonces va por el 0 %. */
    private static RangoResponse respuesta(Resultado r) {
        RangoEnum rango = RangoEnum.deNivel(r.nivel());
        RangoEnum siguiente = r.nivel() < RangoEnum.values().length ? RangoEnum.deNivel(r.nivel() + 1) : null;
        int base = rango.getXpMinimo();
        int progreso = siguiente == null ? 100
                : Math.clamp(Math.round((r.xp() - base) * 100f / (siguiente.getXpMinimo() - base)), 0, 100);
        return new RangoResponse(rango.getNivel(), rango.getNombre(), r.xp(), base,
                siguiente != null ? siguiente.getXpMinimo() : null, progreso);
    }

    @Override
    @Transactional
    public void marcarVistos(AvisosVistosDTO dto, UserEntity user) {
        if (!dto.trofeos().isEmpty()) {
            trofeos.marcarVistos(user.getId(), dto.trofeos());
        }
        // No puede darse por visto un rango que no ha tenido.
        int mejor = rangos.findById(user.getId()).map(RangoUsuarioEntity::getMejor).orElse(1);
        rangos.marcarVisto(user.getId(), Math.min(dto.nivel(), mejor));
    }
}
