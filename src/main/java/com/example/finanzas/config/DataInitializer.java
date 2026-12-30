package com.example.finanzas.config;

import com.example.finanzas.model.enums.RoleEnum;
import com.example.finanzas.model.UserEntity;
import com.example.finanzas.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Siembra usuarios de demostración (admin/usuario) SOLO cuando
 * {@code app.demo-users.enabled=true}. Las contraseñas se dan por configuración
 * (app.demo-users.admin-password y app.demo-users.user-password) y nunca van en
 * el código, que es público: sin contraseña, ese usuario no se crea.
 */
@Component
@ConditionalOnProperty(prefix = "app.demo-users", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.demo-users.admin-password:}")
    private String adminPassword;

    @Value("${app.demo-users.user-password:}")
    private String userPassword;

    @Override
    public void run(ApplicationArguments args) {
        crear("admin", adminPassword, RoleEnum.ROLE_ADMIN);
        crear("usuario", userPassword, RoleEnum.ROLE_USER);
    }

    private void crear(String username, String password, RoleEnum role) {
        if (password.isBlank() || userRepository.existsByUsername(username)) {
            return;
        }
        userRepository.save(UserEntity.builder()
                .username(username)
                .password(passwordEncoder.encode(password))
                .role(role)
                .build());
    }
}
