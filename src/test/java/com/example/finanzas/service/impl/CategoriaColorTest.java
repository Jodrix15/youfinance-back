package com.example.finanzas.service.impl;

import com.example.finanzas.dto.categoria.CrearCategoria;
import com.example.finanzas.model.CategoriaEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.CategoriaGrupoRepository;
import com.example.finanzas.repository.GastoRecurrenteRepository;
import com.example.finanzas.repository.PresupuestoRepository;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CategoriaColorTest extends ServiceTestBase {

    private static final int COLORES = 7;

    private final CategoriaServiceImpl service = new CategoriaServiceImpl(categoriaRepository,
            mock(CategoriaGrupoRepository.class), transaccionRepository, inversionRepository,
            mock(GastoRecurrenteRepository.class), mock(PresupuestoRepository.class));

    @Test
    void conLaPaletaAgotadaLosColoresSeRepartenPorIgual() {
        List<CategoriaEntity> gastos = new ArrayList<>();
        when(categoriaRepository.findByUserIdAndTipo(user.getId(), TipoMovimientoEnum.GASTO)).thenReturn(gastos);
        for (long id = 1; id <= COLORES * 3; id++) {
            CategoriaEntity nueva = service.crear(
                    new CrearCategoria("Gasto " + id, TipoMovimientoEnum.GASTO, null, null, null, null), user);
            nueva.setId(id);
            gastos.add(nueva);
        }
        List<String> colores = gastos.stream().map(CategoriaEntity::getColor).toList();
        for (int vuelta = 0; vuelta < 3; vuelta++) {
            assertThat(colores.subList(vuelta * COLORES, (vuelta + 1) * COLORES)).doesNotHaveDuplicates();
        }
    }
}
