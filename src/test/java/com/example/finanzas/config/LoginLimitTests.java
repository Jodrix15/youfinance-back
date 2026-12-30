package com.example.finanzas.config;

import com.example.finanzas.model.UserEntity;
import com.example.finanzas.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginLimitTests {

    private final UserRepository userRepository = mock(UserRepository.class);

    @Test
    void bloqueaLaCuentaAunqueCambieLaGrafiaDelUsuario() {
        UserEntity user = UserEntity.builder().id(UUID.randomUUID()).username("admin").build();
        // Como MySQL, que encuentra la misma cuenta con otra grafía.
        when(userRepository.findByUsername(anyString())).thenReturn(Optional.of(user));
        LoginFailureLimiter limiter = new LoginFailureLimiter(userRepository, 2, 300);

        limiter.registrarFallo("admin");
        assertThat(limiter.bloqueado("admin")).isFalse();
        limiter.registrarFallo("Ádmin");
        assertThat(limiter.bloqueado("ADMIN")).isTrue();

        limiter.registrarExito(user.getId());
        assertThat(limiter.bloqueado("admin")).isFalse();
    }

    @Test
    void noCuentaUsuariosInexistentes() {
        when(userRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        LoginFailureLimiter limiter = new LoginFailureLimiter(userRepository, 1, 300);
        limiter.registrarFallo("nadie");
        assertThat(limiter.bloqueado("nadie")).isFalse();
    }

    @Test
    void elFiltroLimitaRegistroYLoginPorSeparado() throws Exception {
        LoginRateLimitFilter filter = new LoginRateLimitFilter(1, 300);
        assertThat(estado(filter, "/api/auth/register")).isEqualTo(200);
        assertThat(estado(filter, "/api/auth/register")).isEqualTo(429);
        assertThat(estado(filter, "/api/auth/login")).isEqualTo(200);
        assertThat(estado(filter, "/api/auth/logout")).isEqualTo(200);
        assertThat(estado(filter, "/api/auth/logout")).isEqualTo(200);
    }

    private int estado(LoginRateLimitFilter filter, String ruta) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("POST", ruta), response, new MockFilterChain());
        return response.getStatus();
    }
}
