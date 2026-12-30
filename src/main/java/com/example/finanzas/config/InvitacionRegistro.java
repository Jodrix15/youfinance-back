package com.example.finanzas.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Código de invitación que exige el registro. Se configura con la variable de
 * entorno AUTH_REGISTER_INVITATION_CODE (propiedad auth.register.invitation-code).
 *
 * Sin código configurado el registro queda CERRADO: un entorno nuevo o mal
 * configurado no admite altas. Para dar de alta a alguien se pone un código largo
 * y aleatorio, y se borra al terminar.
 */
@Component
public class InvitacionRegistro {

    private final String codigo;

    public InvitacionRegistro(@Value("${auth.register.invitation-code:}") String codigo) {
        this.codigo = codigo.trim();
    }

    /** Mismo error si el registro está cerrado o si el código falla: no da pistas. */
    public void exigirValida(String recibido) {
        if (codigo.isEmpty() || recibido == null || !coincide(recibido.trim())) {
            throw new AccessDeniedException(
                    "El registro es solo por invitación y el código no es válido");
        }
    }

    // Comparación en tiempo constante, para que la respuesta no delate aciertos parciales.
    private boolean coincide(String recibido) {
        return MessageDigest.isEqual(
                codigo.getBytes(StandardCharsets.UTF_8),
                recibido.getBytes(StandardCharsets.UTF_8));
    }
}
