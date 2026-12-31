package com.example.finanzas.service.impl;
import com.example.finanzas.service.CategoriaService;

import com.example.finanzas.dto.categoria.CrearCategoria;
import com.example.finanzas.dto.categoria.GrupoCategoriaDTO;
import com.example.finanzas.dto.categoria.OrdenarCategoriasDTO;
import com.example.finanzas.dto.categoria.UsoCategoriaResponse;
import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.CategoriaGrupoEntity;
import com.example.finanzas.model.InversionEntity;
import com.example.finanzas.model.PresupuestoEntity;
import com.example.finanzas.model.PresupuestoPartidaEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.OrigenIngresoEnum;
import com.example.finanzas.model.enums.TipoCuentaEnum;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.CategoriaGrupoRepository;
import com.example.finanzas.repository.CategoriaRepository;
import com.example.finanzas.repository.GastoRecurrenteRepository;
import com.example.finanzas.repository.InversionRepository;
import com.example.finanzas.repository.PresupuestoRepository;
import com.example.finanzas.repository.TransaccionRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class CategoriaServiceImpl implements CategoriaService {

    /**
     * Paleta de marca, en el mismo orden que la del front ({@code lib/chartSetup.ts}).
     * Es la lista de colores entre los que se elige cuando el usuario no indica
     * ninguno, y también la que se le ofrece en el formulario.
     */
    private static final List<String> PALETA = List.of(
            "#2f81f7", // azul
            "#1d9e75", // verde
            "#d29922", // ámbar
            "#8b7ec8", // morado
            "#d85a30", // coral
            "#d4537e", // rosa
            "#6e7681"  // gris
    );

    /** Lo que cabe en la columna {@code inversion.nombre}. */
    private static final int MAX_NOMBRE_INVERSION = 120;

    private final CategoriaRepository repository;
    private final CategoriaGrupoRepository grupoRepository;
    private final TransaccionRepository transaccionRepository;
    private final InversionRepository inversionRepository;
    private final GastoRecurrenteRepository gastoRecurrenteRepository;
    private final PresupuestoRepository presupuestoRepository;

    public CategoriaEntity crear(CrearCategoria dto, UserEntity user) {
        CategoriaEntity categoria = new CategoriaEntity();
        categoria.setNombreCategoria(dto.nombre());
        categoria.setTipo(dto.tipo());
        categoria.setOrigenIngreso(resolverOrigen(dto));
        categoria.setColor(resolverColor(dto.color(), dto.tipo(), user, null));
        categoria.setGrupo(resolverGrupo(dto, user));
        categoria.setOrden(alFinal(dto.tipo(), user));
        categoria.setIcono(dto.icono());
        categoria.setUser(user);
        return repository.save(categoria);
    }

    private CategoriaGrupoEntity resolverGrupo(CrearCategoria dto, UserEntity user) {
        if (dto.grupoId() == null) {
            return null;
        }
        CategoriaGrupoEntity grupo = buscarGrupo(dto.grupoId(), user);
        if (grupo.getTipo() != dto.tipo()) {
            throw new IllegalArgumentException("El grupo tiene que ser del mismo tipo que la categoría");
        }
        return grupo;
    }

    /** Orden que deja una categoría detrás de todas las de su tipo. */
    private int alFinal(TipoMovimientoEnum tipo, UserEntity user) {
        return 1 + repository.findByUserIdAndTipo(user.getId(), tipo).stream()
                .mapToInt(CategoriaEntity::getOrden).max().orElse(0);
    }

    public List<CategoriaEntity> listar(UserEntity user) {
        return repository.findOrdenadas(user.getId());
    }

    @Override
    @Transactional
    public CategoriaEntity actualizar(Long id, CrearCategoria dto, UserEntity user) {
        CategoriaEntity categoria = buscarPropia(id, user);
        // Cambiar el tipo de una categoría con movimientos rompería la coherencia
        // de los datos (un gasto pasaría a contarse como ingreso, etc.).
        if (categoria.getTipo() != dto.tipo() && estaEnUso(id)) {
            throw new IllegalStateException(
                    "No puedes cambiar el tipo de una categoría con movimientos asociados");
        }
        if (categoria.getOrigenIngreso() == OrigenIngresoEnum.INVERSION
                && dto.origenIngreso() != OrigenIngresoEnum.INVERSION
                && transaccionRepository.existsByCategoriaIdAndTipoMovimientoAndCuentaTipo(
                        id, TipoMovimientoEnum.INGRESO, TipoCuentaEnum.INVERSION)) {
            throw new IllegalStateException(
                    "No puedes sacar de la familia Inversión una categoría con ingresos en cuentas de inversión");
        }
        categoria.setNombreCategoria(dto.nombre());
        categoria.setTipo(dto.tipo());
        categoria.setOrigenIngreso(resolverOrigen(dto));
        // Sin color en la petición se vuelve al reparto automático: es lo que
        // significa la opción "automático" del formulario.
        categoria.setColor(resolverColor(dto.color(), dto.tipo(), user, categoria.getId()));
        CategoriaGrupoEntity grupo = resolverGrupo(dto, user);
        Long grupoAnterior = categoria.getGrupo() != null ? categoria.getGrupo().getId() : null;
        if (!Objects.equals(grupoAnterior, dto.grupoId())) {
            categoria.setOrden(alFinal(dto.tipo(), user));
        }
        categoria.setGrupo(grupo);
        categoria.setIcono(dto.icono());
        return repository.save(categoria);
    }

    /**
     * Color definitivo de la categoría. Si el usuario elige uno se respeta tal
     * cual (normalizado a minúsculas); si no indica ninguno se toma el primer
     * color de la paleta que no esté ya usado por otra categoría del mismo
     * tipo, de forma que dos categorías hermanas no nacen con el mismo
     * color mientras quede alguno libre. Con la paleta agotada toca el color
     * que menos se repite.
     *
     * @param idActual id de la categoría que se está editando (null al crear):
     *                 su propio color no cuenta como "ocupado".
     */
    private String resolverColor(String colorElegido, TipoMovimientoEnum tipo, UserEntity user, Long idActual) {
        if (colorElegido != null && !colorElegido.isBlank()) {
            return colorElegido.trim().toLowerCase(Locale.ROOT);
        }

        List<CategoriaEntity> hermanas = repository.findByUserIdAndTipo(user.getId(), tipo);
        Map<String, Long> usos = hermanas.stream()
                .filter(c -> !c.getId().equals(idActual))
                .map(CategoriaEntity::getColor)
                .filter(c -> c != null && !c.isBlank())
                .map(c -> c.toLowerCase(Locale.ROOT))
                .collect(Collectors.groupingBy(c -> c, Collectors.counting()));

        return PALETA.stream()
                // A igual número de usos gana el primero de la paleta.
                .min(Comparator.comparingLong(c -> usos.getOrDefault(c, 0L)))
                .orElseThrow();
    }

    /**
     * La familia (origenIngreso) solo tiene sentido en categorías de ingreso:
     * es obligatoria cuando el tipo es INGRESO y se ignora (queda null) en el
     * resto. Cambiar solo la familia de una categoría en uso es seguro porque
     * no altera el signo del importe de sus movimientos.
     */
    private OrigenIngresoEnum resolverOrigen(CrearCategoria dto) {
        if (dto.tipo() == TipoMovimientoEnum.INGRESO) {
            if (dto.origenIngreso() == null) {
                throw new IllegalArgumentException(
                        "Una categoría de ingreso debe indicar su familia (Activo, Pasivo o Inversión)");
            }
            return dto.origenIngreso();
        }
        return null;
    }

    @Override
    public List<CategoriaGrupoEntity> listarGrupos(UserEntity user) {
        return grupoRepository.findByUserIdOrderByOrdenAscIdAsc(user.getId());
    }

    @Override
    @Transactional
    public CategoriaGrupoEntity crearGrupo(GrupoCategoriaDTO dto, UserEntity user) {
        exigirNombreLibre(dto.nombre(), dto.tipo(), null, user);
        CategoriaGrupoEntity grupo = new CategoriaGrupoEntity();
        grupo.setUser(user);
        grupo.setNombre(dto.nombre().trim());
        grupo.setTipo(dto.tipo());
        grupo.setOrden(1 + listarGrupos(user).stream().mapToInt(CategoriaGrupoEntity::getOrden).max().orElse(0));
        return grupoRepository.save(grupo);
    }

    @Override
    @Transactional
    public CategoriaGrupoEntity renombrarGrupo(Long id, GrupoCategoriaDTO dto, UserEntity user) {
        CategoriaGrupoEntity grupo = buscarGrupo(id, user);
        exigirNombreLibre(dto.nombre(), grupo.getTipo(), id, user);
        grupo.setNombre(dto.nombre().trim());
        return grupoRepository.save(grupo);
    }

    /** Dos grupos con el mismo nombre se confundirían en los desplegables. */
    private void exigirNombreLibre(String nombre, TipoMovimientoEnum tipo, Long idActual, UserEntity user) {
        boolean repetido = listarGrupos(user).stream()
                .filter(g -> g.getTipo() == tipo && !g.getId().equals(idActual))
                .anyMatch(g -> g.getNombre().equalsIgnoreCase(nombre.trim()));
        if (repetido) {
            throw new IllegalStateException("Ya tienes un grupo con ese nombre");
        }
    }

    @Override
    @Transactional
    public void eliminarGrupo(Long id, UserEntity user) {
        // La clave foránea deja sus categorías sin grupo (ON DELETE SET NULL).
        grupoRepository.delete(buscarGrupo(id, user));
    }

    /**
     * Tiene que llegar cada grupo y cada categoría del tipo, una sola vez. Si no
     * cuadra es que algo ha cambiado en otra pestaña, y guardarlo a medias
     * dejaría categorías descolocadas.
     */
    @Override
    @Transactional
    public void ordenar(OrdenarCategoriasDTO dto, UserEntity user) {
        Map<Long, CategoriaEntity> categorias = repository.findByUserIdAndTipo(user.getId(), dto.tipo()).stream()
                .collect(Collectors.toMap(CategoriaEntity::getId, Function.identity()));
        Map<Long, CategoriaGrupoEntity> grupos = listarGrupos(user).stream()
                .filter(g -> g.getTipo() == dto.tipo())
                .collect(Collectors.toMap(CategoriaGrupoEntity::getId, Function.identity()));
        List<Long> idsCategorias = dto.grupos().stream().flatMap(g -> g.categorias().stream()).toList();
        List<Long> idsGrupos = dto.grupos().stream().map(OrdenarCategoriasDTO.Grupo::grupoId)
                .filter(Objects::nonNull).toList();
        if (!mismos(idsCategorias, categorias.keySet()) || !mismos(idsGrupos, grupos.keySet())) {
            throw new IllegalStateException("Tus categorías han cambiado mientras las ordenabas. Vuelve a intentarlo");
        }

        int ordenGrupo = 1;
        int orden = 1;
        for (OrdenarCategoriasDTO.Grupo g : dto.grupos()) {
            CategoriaGrupoEntity grupo = g.grupoId() == null ? null : grupos.get(g.grupoId());
            if (grupo != null) {
                grupo.setOrden(ordenGrupo++);
            }
            for (Long id : g.categorias()) {
                CategoriaEntity categoria = categorias.get(id);
                categoria.setGrupo(grupo);
                categoria.setOrden(orden++);
            }
        }
    }

    private static boolean mismos(List<Long> recibidos, Set<Long> propios) {
        return recibidos.size() == propios.size() && propios.equals(new HashSet<>(recibidos));
    }

    private CategoriaGrupoEntity buscarGrupo(Long id, UserEntity user) {
        return grupoRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new EntityNotFoundException("Grupo no encontrado"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UsoCategoriaResponse> usos(UserEntity user) {
        Map<Long, Long> movimientos = new HashMap<>();
        Set<Long> soloInversion = new HashSet<>();
        for (Object[] fila : transaccionRepository.contarPorCategoria(user.getId())) {
            movimientos.put((Long) fila[0], ((Number) fila[1]).longValue());
            if (((Number) fila[2]).longValue() > 0) {
                soloInversion.add((Long) fila[0]);
            }
        }
        Map<Long, Long> recurrentes = contados(gastoRecurrenteRepository.contarPorCategoria(user.getId()));
        Map<Long, Long> inversiones = contados(inversionRepository.contarPorCategoria(user.getId()));
        Map<Long, Long> presupuestos = contados(presupuestoRepository.contarPorCategoria(user.getId()));

        return Stream.of(movimientos, recurrentes, inversiones, presupuestos)
                .flatMap(m -> m.keySet().stream())
                .distinct()
                .sorted()
                .map(id -> new UsoCategoriaResponse(id,
                        movimientos.getOrDefault(id, 0L),
                        recurrentes.getOrDefault(id, 0L),
                        inversiones.getOrDefault(id, 0L),
                        presupuestos.getOrDefault(id, 0L),
                        soloInversion.contains(id)))
                .toList();
    }

    private static Map<Long, Long> contados(List<Object[]> filas) {
        return filas.stream().collect(Collectors.toMap(f -> (Long) f[0], f -> ((Number) f[1]).longValue()));
    }

    @Override
    @Transactional
    public void eliminar(Long id, Long destinoId, UserEntity user) {
        CategoriaEntity categoria = buscarPropia(id, user);
        if (destinoId != null) {
            CategoriaEntity destino = buscarPropia(destinoId, user);
            validarDestino(categoria, destino);
            pasarTodo(categoria, destino);
        } else if (estaEnUso(id) || !presupuestoRepository.findConPartidasDe(id).isEmpty()) {
            throw new IllegalStateException(
                    "La categoría está en uso: elige a qué otra categoría pasar lo que tiene");
        }
        repository.delete(categoria);
    }

    private void validarDestino(CategoriaEntity categoria, CategoriaEntity destino) {
        if (destino.getId().equals(categoria.getId())) {
            throw new IllegalArgumentException("Elige una categoría distinta de la que vas a eliminar");
        }
        if (destino.getTipo() != categoria.getTipo()) {
            throw new IllegalArgumentException("La otra categoría tiene que ser del mismo tipo");
        }
        if (destino.getOrigenIngreso() != OrigenIngresoEnum.INVERSION
                && transaccionRepository.existsByCategoriaIdAndTipoMovimientoAndCuentaTipo(
                        categoria.getId(), TipoMovimientoEnum.INGRESO, TipoCuentaEnum.INVERSION)) {
            throw new IllegalStateException(
                    "Tiene ingresos en cuentas de inversión: solo pueden pasar a una categoría de la familia Inversión");
        }
    }

    /** Si algo nuevo apunta a una categoría, tiene que pasar aquí y contarse en {@link #usos}. */
    private void pasarTodo(CategoriaEntity categoria, CategoriaEntity destino) {
        for (InversionEntity inversion : inversionRepository.findByCategoriaId(categoria.getId())) {
            // Sin nombre propio se mostraba el de la categoría: se guarda para no perderlo.
            if (inversion.getNombre() == null || inversion.getNombre().isBlank()) {
                String nombre = categoria.getNombreCategoria();
                inversion.setNombre(nombre.substring(0, Math.min(nombre.length(), MAX_NOMBRE_INVERSION)));
            }
            inversion.setCategoria(destino);
        }
        for (PresupuestoEntity presupuesto : presupuestoRepository.findConPartidasDe(categoria.getId())) {
            pasarPartidas(presupuesto, categoria, destino);
        }
        // Las partidas sobrantes tienen que borrarse antes que la categoría a la que apuntan.
        presupuestoRepository.flush();
        transaccionRepository.pasarACategoria(categoria, destino);
        gastoRecurrenteRepository.pasarACategoria(categoria, destino);
    }

    /**
     * Cada partida se compara con todo el gasto de su categoría. Si el presupuesto
     * ya tenía una de la categoría de destino, se suman: con dos, el mismo gasto
     * saldría dos veces.
     */
    private static void pasarPartidas(PresupuestoEntity presupuesto, CategoriaEntity categoria, CategoriaEntity destino) {
        PresupuestoPartidaEntity queda = presupuesto.getPartidas().stream()
                .filter(p -> esDe(p, destino))
                .findFirst()
                .orElse(null);
        for (PresupuestoPartidaEntity partida : List.copyOf(presupuesto.getPartidas())) {
            if (!esDe(partida, categoria)) {
                continue;
            }
            if (queda == null) {
                partida.setCategoria(destino);
                queda = partida;
            } else {
                queda.setImporte(queda.getImporte().add(partida.getImporte()));
                presupuesto.getPartidas().remove(partida);
            }
        }
    }

    private static boolean esDe(PresupuestoPartidaEntity partida, CategoriaEntity categoria) {
        return partida.getCategoria() != null && partida.getCategoria().getId().equals(categoria.getId());
    }

    private CategoriaEntity buscarPropia(Long id, UserEntity user) {
        return repository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new EntityNotFoundException("Categoría no encontrada"));
    }

    private boolean estaEnUso(Long categoriaId) {
        return transaccionRepository.existsByCategoriaId(categoriaId)
                || inversionRepository.existsByCategoriaId(categoriaId)
                || gastoRecurrenteRepository.existsByCategoriaId(categoriaId);
    }
}
