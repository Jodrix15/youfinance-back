package com.example.finanzas.service.security;

import com.example.finanzas.model.UserEntity;
import com.example.finanzas.service.impl.securityImpl.JwtServiceImpl;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final byte[] CLAVE = "clave-inventada-solo-para-los-tests-1".getBytes();
    private static final byte[] OTRA_CLAVE = "clave-inventada-solo-para-los-tests-2".getBytes();

    private final JwtServiceImpl servicio = servicio(CLAVE, 60_000);
    private final UserEntity ana = UserEntity.builder().username("ana").password("hash-1").build();

    @Test
    void elTokenValeParaSuUsuarioYNoParaOtro() {
        String token = servicio.generateToken(ana);
        assertThat(servicio.isTokenValid(token, ana)).isTrue();
        assertThat(servicio.isTokenValid(token,
                UserEntity.builder().username("luis").password("hash-1").build())).isFalse();
    }

    @Test
    void dejaDeValerAlCambiarLaContrasena() {
        String token = servicio.generateToken(ana);
        ana.setPassword("hash-2");
        assertThat(servicio.isTokenValid(token, ana)).isFalse();
    }

    @Test
    void unTokenAntiguoSinHuellaNoVale() {
        SecretKey clave = Keys.hmacShaKeyFor(CLAVE);
        String antiguo = Jwts.builder().subject("ana")
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(clave).compact();
        assertThat(servicio.isTokenValid(antiguo, ana)).isFalse();
    }

    @Test
    void rechazaCaducadosYFirmadosConOtraClave() {
        String caducado = servicio(CLAVE, -1_000).generateToken(ana);
        String ajeno = servicio(OTRA_CLAVE, 60_000).generateToken(ana);
        assertThatThrownBy(() -> servicio.extractUsername(caducado)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> servicio.extractUsername(ajeno)).isInstanceOf(JwtException.class);
    }

    private static JwtServiceImpl servicio(byte[] clave, long duracionMs) {
        JwtServiceImpl s = new JwtServiceImpl();
        ReflectionTestUtils.setField(s, "secretKey", Base64.getEncoder().encodeToString(clave));
        ReflectionTestUtils.setField(s, "jwtExpiration", duracionMs);
        return s;
    }
}
