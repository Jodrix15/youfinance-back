package com.example.finanzas.service.impl;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.CuentaEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.OrigenIngresoEnum;
import com.example.finanzas.model.enums.TipoCuentaEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.CategoriaRepository;
import com.example.finanzas.repository.CuentaRepository;
import com.example.finanzas.repository.HuchaMovimientoRepository;
import com.example.finanzas.repository.HuchaRepository;
import com.example.finanzas.repository.InversionRepository;
import com.example.finanzas.repository.RecurrentePagoRepository;
import com.example.finanzas.repository.TransaccionRepository;
import org.junit.jupiter.api.BeforeEach;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Datos comunes y un repositorio de transacciones en memoria: sin Spring ni MySQL. */
abstract class ServiceTestBase {

    static final LocalDate FECHA = LocalDate.of(2026, 1, 15);

    final CuentaRepository cuentaRepository = mock(CuentaRepository.class);
    final TransaccionRepository transaccionRepository = mock(TransaccionRepository.class);
    final CategoriaRepository categoriaRepository = mock(CategoriaRepository.class);
    final InversionRepository inversionRepository = mock(InversionRepository.class);
    final HistorialInversiones historial = mock(HistorialInversiones.class);
    final RecurrentePagoRepository recurrentePagoRepository = mock(RecurrentePagoRepository.class);
    final HuchaRepository huchaRepository = mock(HuchaRepository.class);
    final HuchaMovimientoRepository huchaMovimientoRepository = mock(HuchaMovimientoRepository.class);
    final FondosHuchas fondosHuchas = new FondosHuchas(huchaRepository, huchaMovimientoRepository, transaccionRepository);
    final CuentaServiceImpl cuentaService = new CuentaServiceImpl(
            cuentaRepository, transaccionRepository, categoriaRepository, inversionRepository, historial,
            recurrentePagoRepository, fondosHuchas,
            new EnlacesPrestamos(mock(com.example.finanzas.repository.PrestamoRepository.class)));

    final Map<Long, TransaccionEntity> apuntes = new LinkedHashMap<>();
    private long siguienteId = 100;

    UserEntity user;
    CuentaEntity corriente;
    CuentaEntity ahorro;
    CuentaEntity broker;
    CategoriaEntity nomina;
    CategoriaEntity dividendos;
    CategoriaEntity comida;
    CategoriaEntity fondos;

    @BeforeEach
    void datosComunes() {
        user = new UserEntity();
        user.setId(UUID.randomUUID());
        corriente = cuenta(1L, "Corriente", TipoCuentaEnum.CORRIENTE, "1000");
        ahorro = cuenta(2L, "Ahorro", TipoCuentaEnum.CORRIENTE, "0");
        broker = cuenta(3L, "Broker", TipoCuentaEnum.INVERSION, "500");
        nomina = categoria(10L, "Nómina", TipoMovimientoEnum.INGRESO, OrigenIngresoEnum.ACTIVO);
        dividendos = categoria(11L, "Dividendos", TipoMovimientoEnum.INGRESO, OrigenIngresoEnum.INVERSION);
        comida = categoria(12L, "Comida", TipoMovimientoEnum.GASTO, null);
        fondos = categoria(13L, "Fondos", TipoMovimientoEnum.INVERSION, null);

        when(cuentaRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(categoriaRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(inversionRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(transaccionRepository.save(any())).thenAnswer(i -> guardar(i.getArgument(0)));
        doAnswer(i -> {
            i.<List<TransaccionEntity>>getArgument(0).forEach(this::guardar);
            return null;
        }).when(transaccionRepository).insertarEnLote(any());
        when(transaccionRepository.findById(anyLong()))
                .thenAnswer(i -> Optional.ofNullable(apuntes.get(i.<Long>getArgument(0))));
        when(transaccionRepository.findAllById(any())).thenAnswer(i -> apuntes.values().stream()
                .filter(t -> i.<java.util.List<Long>>getArgument(0).contains(t.getId())).toList());
        when(transaccionRepository.findByTransferenciaId(anyString())).thenAnswer(i -> apuntes.values().stream()
                .filter(t -> i.getArgument(0).equals(t.getTransferenciaId())).toList());
        when(transaccionRepository.sumaDeCuenta(anyLong())).thenAnswer(i -> apuntes.values().stream()
                .filter(t -> t.getCuenta().getId().equals(i.<Long>getArgument(0)))
                .map(TransaccionEntity::getImporte).reduce(BigDecimal.ZERO, BigDecimal::add));
        when(transaccionRepository.existsByCuentaId(anyLong())).thenAnswer(i -> apuntes.values().stream()
                .anyMatch(t -> t.getCuenta().getId().equals(i.<Long>getArgument(0))));
        doAnswer(i -> apuntes.remove(i.<TransaccionEntity>getArgument(0).getId()))
                .when(transaccionRepository).delete(any());
        doAnswer(i -> {
            i.<Iterable<TransaccionEntity>>getArgument(0).forEach(t -> apuntes.remove(t.getId()));
            return null;
        }).when(transaccionRepository).deleteAll(any());
    }

    private TransaccionEntity guardar(TransaccionEntity t) {
        if (t.getId() == null) {
            t.setId(siguienteId++);
        }
        apuntes.put(t.getId(), t);
        return t;
    }

    CuentaEntity cuenta(Long id, String nombre, TipoCuentaEnum tipo, String saldoInicial) {
        CuentaEntity cuenta = new CuentaEntity();
        cuenta.setId(id);
        cuenta.setUser(user);
        cuenta.setNombreCuenta(nombre);
        cuenta.setTipo(tipo);
        cuenta.setSaldoInicial(new BigDecimal(saldoInicial));
        when(cuentaRepository.findById(id)).thenReturn(Optional.of(cuenta));
        return cuenta;
    }

    CategoriaEntity categoria(Long id, String nombre, TipoMovimientoEnum tipo, OrigenIngresoEnum origen) {
        CategoriaEntity categoria = new CategoriaEntity();
        categoria.setId(id);
        categoria.setUser(user);
        categoria.setNombreCategoria(nombre);
        categoria.setTipo(tipo);
        categoria.setOrigenIngreso(origen);
        when(categoriaRepository.findById(id)).thenReturn(Optional.of(categoria));
        when(categoriaRepository.findByIdAndUserId(id, user.getId())).thenReturn(Optional.of(categoria));
        return categoria;
    }

    /** Apunte ya existente, sin pasar por las validaciones del servicio. */
    TransaccionEntity existente(CuentaEntity cuenta, TipoMovimientoEnum tipo, CategoriaEntity categoria, String importe) {
        TransaccionEntity t = new TransaccionEntity();
        t.setUser(user);
        t.setCuenta(cuenta);
        t.setTipoMovimiento(tipo);
        t.setCategoria(categoria);
        t.setImporte(new BigDecimal(importe));
        t.setFechaTransaccion(FECHA);
        return guardar(t);
    }

    static TransaccionDTO movimiento(TipoMovimientoEnum tipo, CategoriaEntity categoria, String importe) {
        return new TransaccionDTO(tipo, categoria.getId(), null, new BigDecimal(importe), "nota", FECHA);
    }

    static TransaccionDTO transferencia(CuentaEntity otra, String importe) {
        return new TransaccionDTO(TipoMovimientoEnum.TRANSFERENCIA, null, otra.getId(),
                new BigDecimal(importe), "traspaso", FECHA);
    }

    BigDecimal saldo(CuentaEntity cuenta) {
        return cuentaService.getCuenta(cuenta.getId(), user).getSaldo();
    }
}
