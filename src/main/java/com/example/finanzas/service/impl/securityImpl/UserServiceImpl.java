package com.example.finanzas.service.impl.securityImpl;
import com.example.finanzas.service.security.UserService;
import com.example.finanzas.service.security.JwtService;

import com.example.finanzas.config.InvitacionRegistro;
import com.example.finanzas.config.LoginFailureLimiter;
import com.example.finanzas.config.PoliticaContrasena;
import com.example.finanzas.dto.auth.LoginResponse;
import com.example.finanzas.dto.auth.RegisterRequest;
import com.example.finanzas.dto.user.ChangePasswordRequest;
import com.example.finanzas.dto.user.UpdatePreferencesRequest;
import com.example.finanzas.dto.user.UpdateProfileRequest;
import com.example.finanzas.dto.user.UserProfileResponse;
import com.example.finanzas.dto.user.UsuarioResponse;
import com.example.finanzas.model.enums.RoleEnum;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    /** Sin caracteres que se confundan al dictarlos o copiarlos a mano (0/o, 1/l/i). */
    private static final String LETRAS_CLARAS = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom AZAR = new SecureRandom();
    /** De sobra para la disposición de todos los widgets. */
    private static final int MAX_CONFIG_DASHBOARD = 100_000;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final InvitacionRegistro invitacionRegistro;
    private final LoginFailureLimiter loginFailureLimiter;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));
    }

    public LoginResponse register(RegisterRequest request) {
        // Lo primero: sin invitación válida no se dice ni si el usuario existe.
        invitacionRegistro.exigirValida(request.getInvitationCode());
        PoliticaContrasena.exigirValida(request.getPassword(), request.getUsername());
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new IllegalArgumentException("El nombre de usuario ya existe");
        }
        UserEntity user = UserEntity.builder()
                .username(request.getUsername())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(RoleEnum.ROLE_USER)
                .build();
        userRepository.save(user);
        return LoginResponse.builder()
                .token(jwtService.generateToken(user))
                .username(user.getUsername())
                .role(user.getRole().name())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(String username) {
        return toResponse(findUser(username), null);
    }

    @Override
    @Transactional
    public UserProfileResponse updateProfile(String username, UpdateProfileRequest request) {
        UserEntity user = findUser(username);

        String nuevoUsername = request.getUsername().trim();
        boolean usernameCambiado = !nuevoUsername.equals(user.getUsername());
        if (usernameCambiado && userRepository.existsByUsername(nuevoUsername)) {
            throw new IllegalArgumentException("El nombre de usuario ya existe");
        }

        String nuevoEmail = StringUtils.hasText(request.getEmail()) ? request.getEmail().trim() : null;
        boolean emailCambiado = nuevoEmail != null && !nuevoEmail.equalsIgnoreCase(user.getEmail());
        if (emailCambiado && userRepository.existsByEmail(nuevoEmail)) {
            throw new IllegalArgumentException("El email ya está en uso");
        }

        user.setUsername(nuevoUsername);
        user.setEmail(nuevoEmail);
        // "" desde el front significa eliminar la foto.
        user.setFotoPerfil(StringUtils.hasText(request.getFotoPerfil()) ? request.getFotoPerfil() : null);
        userRepository.save(user);

        // Si cambió el username, el JWT anterior (subject = username) deja de ser válido:
        // emitimos uno nuevo para que el front no pierda la sesión.
        String token = usernameCambiado ? jwtService.generateToken(user) : null;
        return toResponse(user, token);
    }

    @Override
    @Transactional
    public String changePassword(String username, ChangePasswordRequest request) {
        UserEntity user = findUser(username);
        exigirContrasena(user, request.getCurrentPassword(), "La contraseña actual no es correcta");
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new IllegalArgumentException("La nueva contraseña debe ser distinta de la actual");
        }
        PoliticaContrasena.exigirValida(request.getNewPassword(), username);
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        loginFailureLimiter.registrarExito(user.getId());
        return jwtService.generateToken(user);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UsuarioResponse> listarUsuarios() {
        return userRepository.findAll(Sort.by("username")).stream().map(UsuarioResponse::from).toList();
    }

    @Override
    @Transactional
    public String ponerContrasenaTemporal(UUID id, String admin, String contrasenaAdmin) {
        UserEntity quienPide = findUser(admin);
        exigirContrasena(quienPide, contrasenaAdmin, "Tu contraseña no es correcta");
        if (quienPide.getId().equals(id)) {
            throw new IllegalArgumentException("Para cambiar tu propia contraseña usa Ajustes > Seguridad");
        }
        UserEntity user = userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));
        String temporal = contrasenaAleatoria();
        user.setPassword(passwordEncoder.encode(temporal));
        userRepository.save(user);
        // Si se había bloqueado de tanto probar, que pueda entrar ya.
        loginFailureLimiter.registrarExito(id);
        return temporal;
    }

    /** Tres grupos de cuatro, como "k7mw-p3xe-9rtb": fácil de dictar e imposible de adivinar. */
    private static String contrasenaAleatoria() {
        StringBuilder sb = new StringBuilder(14);
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-');
            }
            sb.append(LETRAS_CLARAS.charAt(AZAR.nextInt(LETRAS_CLARAS.length())));
        }
        return sb.toString();
    }

    // Cuenta junto con los fallos del login: quien encuentre una sesión abierta
    // tampoco puede probar contraseñas aquí sin límite.
    private void exigirContrasena(UserEntity user, String contrasena, String error) {
        if (loginFailureLimiter.bloqueado(user.getUsername())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Demasiados intentos fallidos. Espera unos minutos e inténtalo de nuevo.");
        }
        if (!passwordEncoder.matches(contrasena, user.getPassword())) {
            loginFailureLimiter.registrarFallo(user.getUsername());
            throw new IllegalArgumentException(error);
        }
    }

    @Override
    @Transactional
    public UserProfileResponse updatePreferences(String username, UpdatePreferencesRequest request) {
        UserEntity user = findUser(username);
        user.setMoneda(request.getMoneda());
        user.setIdioma(request.getIdioma());
        userRepository.save(user);
        return toResponse(user, null);
    }

    @Override
    @Transactional(readOnly = true)
    public String getDashboardConfig(String username) {
        UserEntity user = findUser(username);
        String raw = user.getDashboardConfig();
        if (StringUtils.hasText(raw)) {
            return raw;
        }
        // Usuario sin config propia (p. ej. recién registrado): hereda la
        // disposición del admin como plantilla, si existe. No se persiste: en
        // cuanto el usuario reordene su dashboard se guardará la suya propia.
        if (user.getRole() != RoleEnum.ROLE_ADMIN) {
            return userRepository.findFirstByRole(RoleEnum.ROLE_ADMIN)
                    .map(UserEntity::getDashboardConfig)
                    .filter(StringUtils::hasText)
                    .orElse(null);
        }
        return null;
    }

    @Override
    @Transactional
    public String updateDashboardConfig(String username, String config) {
        if (config != null && config.length() > MAX_CONFIG_DASHBOARD) {
            throw new IllegalArgumentException("La configuración del dashboard es demasiado grande");
        }
        UserEntity user = findUser(username);
        user.setDashboardConfig(StringUtils.hasText(config) ? config : null);
        userRepository.save(user);
        return user.getDashboardConfig();
    }

    private UserEntity findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));
    }

    private UserProfileResponse toResponse(UserEntity user, String token) {
        return UserProfileResponse.builder()
                .username(user.getUsername())
                .email(user.getEmail())
                .role(user.getRole().name())
                .fotoPerfil(user.getFotoPerfil())
                .moneda(user.getMoneda())
                .idioma(user.getIdioma())
                .token(token)
                .build();
    }
}
