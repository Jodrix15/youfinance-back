package com.example.finanzas.service;

import com.example.finanzas.config.InvitacionRegistro;
import com.example.finanzas.config.LoginFailureLimiter;
import com.example.finanzas.dto.auth.RegisterRequest;
import com.example.finanzas.repository.UserRepository;
import com.example.finanzas.service.impl.securityImpl.UserServiceImpl;
import com.example.finanzas.service.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class RegistroPorInvitacionTests {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserServiceImpl service = new UserServiceImpl(
            userRepository, mock(PasswordEncoder.class), mock(JwtService.class),
            new InvitacionRegistro("codigo-largo"), mock(LoginFailureLimiter.class));

    @Test
    void sinInvitacionValidaNiSiquieraConsultaLaBaseDeDatos() {
        assertThatThrownBy(() -> service.register(peticion("otro")))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    void conInvitacionValidaCreaElUsuario() {
        assertThat(service.register(peticion("codigo-largo")).getUsername()).isEqualTo("ana");
        verify(userRepository).save(any());
    }

    private RegisterRequest peticion(String codigo) {
        RegisterRequest request = new RegisterRequest();
        request.setUsername("ana");
        request.setPassword("gato verde lunes");
        request.setInvitationCode(codigo);
        return request;
    }
}
