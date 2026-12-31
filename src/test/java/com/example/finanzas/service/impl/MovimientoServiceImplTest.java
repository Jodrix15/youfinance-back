package com.example.finanzas.service.impl;

import com.example.finanzas.dto.movimiento.MovimientosPageResponse;
import com.example.finanzas.dto.movimiento.TotalDiaResponse;
import com.example.finanzas.model.TransaccionEntity;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.model.enums.TipoMovimientoEnum;
import com.example.finanzas.repository.RecurrentePagoRepository;
import com.example.finanzas.repository.TransaccionRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MovimientoServiceImplTest {

    private static final LocalDate DIA_2 = LocalDate.of(2026, 5, 2);
    private static final LocalDate DIA_3 = LocalDate.of(2026, 5, 3);

    private final TransaccionRepository repository = mock(TransaccionRepository.class);
    private final MovimientoServiceImpl service = new MovimientoServiceImpl(
            repository, mock(RecurrentePagoRepository.class));
    private final UserEntity user = new UserEntity();

    @Test
    void ordenadoPorFechaTraeLosTotalesDeLosDiasDeLaPagina() {
        paginaCon(DIA_3, DIA_2);
        when(repository.totalesPorDia(any(), any(), any(), any(), any(), any(), any(), eq(DIA_2), eq(DIA_3)))
                .thenReturn(List.of(
                        new Object[]{DIA_3, 4L, new BigDecimal("-12.50")},
                        new Object[]{DIA_2, 1L, null}));

        assertThat(buscar("fechaTransaccion").dias()).containsExactly(
                new TotalDiaResponse(DIA_3, 4, new BigDecimal("-12.50")),
                new TotalDiaResponse(DIA_2, 1, null));
    }

    @Test
    void conOtroOrdenNoCalculaDias() {
        paginaCon(DIA_3, DIA_2);
        assertThat(buscar("importe").dias()).isEmpty();
        verify(repository, never()).totalesPorDia(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void desempataPorIdEnElMismoSentido() {
        paginaCon(DIA_3);
        buscar("categoria.nombreCategoria");
        ArgumentCaptor<Pageable> pedido = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).buscar(any(), any(), any(), any(), any(), any(), any(), pedido.capture());
        assertThat(pedido.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "c.nombreCategoria", "id"));
    }

    @Test
    void soloOrdenaPorCamposDelMovimiento() {
        assertThatThrownBy(() -> buscar("user.password")).isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).buscar(any(), any(), any(), any(), any(), any(), any(), any());
    }

    private MovimientosPageResponse buscar(String campo) {
        return service.buscar(user, null, 1L, null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, campo)));
    }

    private void paginaCon(LocalDate... fechas) {
        List<TransaccionEntity> filas = java.util.Arrays.stream(fechas).map(f -> {
            TransaccionEntity t = new TransaccionEntity();
            t.setFechaTransaccion(f);
            t.setImporte(BigDecimal.ONE);
            t.setTipoMovimiento(TipoMovimientoEnum.INGRESO);
            return t;
        }).toList();
        when(repository.buscar(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(i -> new PageImpl<>(filas, i.getArgument(7), filas.size()));
    }
}
