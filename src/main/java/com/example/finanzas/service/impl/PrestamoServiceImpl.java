package com.example.finanzas.service.impl;

import com.example.finanzas.dto.cuenta.TransaccionDTO;
import com.example.finanzas.dto.prestamo.CobroDTO;
import com.example.finanzas.dto.prestamo.PersonaDebeDTO;
import com.example.finanzas.dto.prestamo.PrestamoDTO;
import com.example.finanzas.dto.prestamo.PrestamoResponse;
import com.example.finanzas.model.PrestamoCobroEntity;
import com.example.finanzas.model.PrestamoEntity;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.PrestamoRepository;
import com.example.finanzas.repository.TransaccionRepository;
import com.example.finanzas.service.CuentaService;
import com.example.finanzas.service.PrestamoService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class PrestamoServiceImpl implements PrestamoService {

    private final PrestamoRepository repository;
    private final TransaccionRepository transaccionRepository;
    private final CuentaService cuentaService;
    private final EnlacesPrestamos enlaces;

    @Override
    @Transactional(readOnly = true)
    public List<PrestamoResponse> getTodos(UserEntity user) {
        return repository.delUsuario(user.getId()).stream().map(PrestamoResponse::from).toList();
    }

    @Override
    public PrestamoResponse crear(PrestamoDTO dto, UserEntity user) {
        PrestamoEntity p = new PrestamoEntity();
        p.setUser(user);
        aplicar(p, dto);
        if (dto.cuentaId() != null) {
            p.setTransaccion(cuentaService.apuntarSinCategoria(dto.cuentaId(), TipoMovimientoEnum.GASTO,
                    dto.importe(), descripcionDe(p), dto.fecha(), user));
        }
        return PrestamoResponse.from(repository.save(p));
    }

    @Override
    public PrestamoResponse editar(Long id, PrestamoDTO dto, UserEntity user) {
        PrestamoEntity p = cargar(id, user);
        if (dto.importe().compareTo(p.devuelto()) < 0) {
            throw new IllegalArgumentException("Ya te ha devuelto " + FondosHuchas.euros(p.devuelto())
                    + ": no puede deberte menos");
        }
        TransaccionEntity gasto = p.getTransaccion();
        if (gasto != null) {
            BigDecimal deOtros = enlaces.prestadoCon(gasto.getId()).subtract(p.getImporte());
            // Apuntado desde Me deben: el movimiento es el préstamo y cambia con él.
            boolean esElPrestamo = gasto.getCategoria() == null && gasto.getImporte().abs().compareTo(p.getImporte()) == 0;
            if (!esElPrestamo && deOtros.add(dto.importe()).compareTo(gasto.getImporte().abs()) > 0) {
                throw new IllegalArgumentException("No pueden deberte más de lo que pagaste: "
                        + FondosHuchas.euros(gasto.getImporte().abs().subtract(deOtros)));
            }
            if (esElPrestamo) {
                boolean suTexto = descripcionDe(p).equals(gasto.getDescripcion());
                aplicar(p, dto);
                cuentaService.updateTransaccion(gasto.getCuenta().getId(), gasto.getId(), new TransaccionDTO(
                        TipoMovimientoEnum.GASTO, null, null, dto.importe(),
                        suTexto ? descripcionDe(p) : gasto.getDescripcion(), dto.fecha()), user);
            }
        }
        aplicar(p, dto);
        return PrestamoResponse.from(repository.save(p));
    }

    @Override
    public void borrar(Long id, UserEntity user) {
        repository.delete(cargar(id, user));
    }

    @Override
    public PrestamoResponse cobrar(Long id, CobroDTO dto, UserEntity user) {
        PrestamoEntity p = cargar(id, user);
        if (p.getPerdidoEl() != null) {
            throw new IllegalStateException("Lo diste por perdido: vuelve a esperarlo antes de apuntar una devolución");
        }
        TransaccionEntity ingreso;
        if (dto.transaccionId() != null) {
            ingreso = cargarMovimiento(dto.transaccionId(), user);
            if (ingreso.getTipoMovimiento() != TipoMovimientoEnum.INGRESO || ingreso.getCuenta().esDeInversion()) {
                throw new IllegalArgumentException("Una devolución tiene que ser un ingreso de una cuenta corriente");
            }
            if (repository.queDevuelve(ingreso.getId()).isPresent()) {
                throw new IllegalStateException("Ese ingreso ya es la devolución de otro préstamo");
            }
            exigirQueLoDeba(p, ingreso.getImporte());
        } else {
            if (dto.cuentaId() == null || dto.importe() == null || dto.fecha() == null) {
                throw new IllegalArgumentException("Falta la cuenta, el importe o la fecha de la devolución");
            }
            exigirQueLoDeba(p, dto.importe());
            ingreso = cuentaService.apuntarSinCategoria(dto.cuentaId(), TipoMovimientoEnum.INGRESO,
                    dto.importe(), "Devolución de " + p.getQuien(), dto.fecha(), user);
        }
        PrestamoCobroEntity cobro = new PrestamoCobroEntity();
        cobro.setPrestamo(p);
        cobro.setTransaccion(ingreso);
        p.getCobros().add(cobro);
        try {
            return PrestamoResponse.from(repository.saveAndFlush(p));
        } catch (DataIntegrityViolationException e) {
            // Dos peticiones a la vez (doble clic): la base de datos solo deja una.
            throw new IllegalStateException("Esa devolución ya se había guardado", e);
        }
    }

    @Override
    public PrestamoResponse soltarCobro(Long id, Long transaccionId, UserEntity user) {
        PrestamoEntity p = cargar(id, user);
        if (!p.getCobros().removeIf(c -> c.getTransaccion().getId().equals(transaccionId))) {
            throw new EntityNotFoundException("Esa devolución ya no existe");
        }
        return PrestamoResponse.from(repository.save(p));
    }

    @Override
    public PrestamoResponse marcarPerdido(Long id, boolean perdido, UserEntity user) {
        PrestamoEntity p = cargar(id, user);
        if (perdido && p.pendiente().signum() == 0) {
            throw new IllegalStateException("No queda nada por devolver");
        }
        p.setPerdidoEl(perdido ? LocalDate.now() : null);
        return PrestamoResponse.from(repository.save(p));
    }

    @Override
    public void repartirGasto(Long transaccionId, List<PersonaDebeDTO> personas, UserEntity user) {
        repartir(cargarMovimiento(transaccionId, user), personas, user);
    }

    @Override
    public TransaccionEntity crearGastoRepartido(Long cuentaId, TransaccionDTO gasto, UserEntity user) {
        TransaccionEntity movimiento = cuentaService.addTransaccionToCuenta(cuentaId, gasto, user);
        repartir(movimiento, gasto.deben(), user);
        return movimiento;
    }

    private void repartir(TransaccionEntity gasto, List<PersonaDebeDTO> personas, UserEntity user) {
        if (gasto.getTipoMovimiento() != TipoMovimientoEnum.GASTO) {
            throw new IllegalArgumentException("Solo te pueden deber una parte de un gasto");
        }
        BigDecimal total = personas.stream().map(PersonaDebeDTO::importe)
                .reduce(enlaces.prestadoCon(gasto.getId()), BigDecimal::add);
        if (total.compareTo(gasto.getImporte().abs()) > 0) {
            throw new IllegalArgumentException("No pueden deberte más de lo que pagaste");
        }
        for (PersonaDebeDTO persona : personas) {
            PrestamoEntity p = new PrestamoEntity();
            p.setUser(user);
            p.setQuien(persona.quien().strip());
            p.setImporte(persona.importe());
            p.setMotivo(gasto.getDescripcion());
            p.setFecha(gasto.getFechaTransaccion());
            p.setTransaccion(gasto);
            repository.save(p);
        }
    }

    private static void aplicar(PrestamoEntity p, PrestamoDTO dto) {
        if (dto.prevista() != null && dto.prevista().isBefore(dto.fecha())) {
            throw new IllegalArgumentException("No te lo puede devolver antes de debértelo: revisa las fechas");
        }
        p.setQuien(dto.quien().strip());
        p.setMotivo(dto.motivo() == null || dto.motivo().isBlank() ? null : dto.motivo().strip());
        p.setImporte(dto.importe());
        p.setFecha(dto.fecha());
        p.setPrevista(dto.prevista());
    }

    private static String descripcionDe(PrestamoEntity p) {
        return "Préstamo a " + p.getQuien();
    }

    private static void exigirQueLoDeba(PrestamoEntity p, BigDecimal importe) {
        if (importe.compareTo(p.pendiente()) > 0) {
            throw new IllegalArgumentException(
                    p.getQuien() + " te debe " + FondosHuchas.euros(p.pendiente()) + ": no puede devolverte más");
        }
    }

    private PrestamoEntity cargar(Long id, UserEntity user) {
        PrestamoEntity p = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Ese préstamo ya no existe"));
        if (!p.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("No tienes acceso a este préstamo");
        }
        return p;
    }

    private TransaccionEntity cargarMovimiento(Long id, UserEntity user) {
        TransaccionEntity t = transaccionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Ese movimiento ya no existe"));
        if (!t.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("No tienes acceso a este movimiento");
        }
        return t;
    }
}
