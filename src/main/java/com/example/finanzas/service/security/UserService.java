package com.example.finanzas.service.security;

import com.example.finanzas.dto.auth.LoginResponse;
import com.example.finanzas.dto.auth.RegisterRequest;
import com.example.finanzas.dto.user.ChangePasswordRequest;
import com.example.finanzas.dto.user.UpdatePreferencesRequest;
import com.example.finanzas.dto.user.UpdateProfileRequest;
import com.example.finanzas.dto.user.UserProfileResponse;
import com.example.finanzas.dto.user.UsuarioResponse;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.util.List;
import java.util.UUID;

public interface UserService extends UserDetailsService {

    LoginResponse register(RegisterRequest request);

    UserProfileResponse getProfile(String username);

    UserProfileResponse updateProfile(String username, UpdateProfileRequest request);

    /** Cambia la contraseña y devuelve el JWT nuevo: los anteriores dejan de valer. */
    String changePassword(String username, ChangePasswordRequest request);

    List<UsuarioResponse> listarUsuarios();

    /**
     * El administrador pone una contraseña aleatoria a otra persona y la recibe para dársela.
     * Las sesiones que esa persona tuviera abiertas dejan de valer.
     */
    String ponerContrasenaTemporal(UUID id, String admin, String contrasenaAdmin);

    UserProfileResponse updatePreferences(String username, UpdatePreferencesRequest request);

    /** Config del dashboard como JSON en texto plano (o null si no hay). */
    String getDashboardConfig(String username);

    /** Guarda el JSON del dashboard tal cual y devuelve lo guardado. */
    String updateDashboardConfig(String username, String config);
}
