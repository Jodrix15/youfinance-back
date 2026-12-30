package com.example.finanzas.config;

import com.example.finanzas.repository.UserRepository;
import com.example.finanzas.model.UserEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Límite de logins fallidos por CUENTA. Complementa a {@link LoginRateLimitFilter},
 * que cuenta por IP y se puede esquivar falseando la cabecera X-Forwarded-For:
 * aquí da igual de dónde venga la petición.
 *
 * Se cuenta por el id del usuario y no por el texto recibido, porque MySQL compara
 * sin mayúsculas ni acentos y "Ádmin" serviría para estrenar contador. Los usuarios
 * que no existen no se cuentan: no hay contraseña que adivinar.
 *
 * Contrapartida: quien insista contra una cuenta puede bloquearla hasta que pase la
 * ventana. Configurable con:
 *  - auth.login.max-failures-per-user  (por defecto 20)
 *  - auth.login.window-seconds         (por defecto 300)
 */
@Component
public class LoginFailureLimiter {

    private final UserRepository userRepository;
    private final int maxFailures;
    private final long windowMillis;
    private final ConcurrentHashMap<UUID, Fallos> fallosPorUsuario = new ConcurrentHashMap<>();

    public LoginFailureLimiter(
            UserRepository userRepository,
            @Value("${auth.login.max-failures-per-user:20}") int maxFailures,
            @Value("${auth.login.window-seconds:300}") long windowSeconds) {
        this.userRepository = userRepository;
        this.maxFailures = maxFailures;
        this.windowMillis = windowSeconds * 1000L;
    }

    public boolean bloqueado(String username) {
        UUID id = idDe(username);
        Fallos fallos = id == null ? null : fallosPorUsuario.get(id);
        return fallos != null && !caducado(fallos) && fallos.total() >= maxFailures;
    }

    public void registrarFallo(String username) {
        UUID id = idDe(username);
        if (id == null) {
            return;
        }
        fallosPorUsuario.compute(id, (k, previo) -> previo == null || caducado(previo)
                ? new Fallos(System.currentTimeMillis(), 1)
                : new Fallos(previo.inicio(), previo.total() + 1));
    }

    public void registrarExito(UUID id) {
        fallosPorUsuario.remove(id);
    }

    private UUID idDe(String username) {
        return userRepository.findByUsername(username).map(UserEntity::getId).orElse(null);
    }

    private boolean caducado(Fallos fallos) {
        return System.currentTimeMillis() - fallos.inicio() > windowMillis;
    }

    private record Fallos(long inicio, int total) {
    }
}
