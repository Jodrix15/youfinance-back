# Seguridad

Cómo se protege la API. El código está en `config/` y `service/impl/securityImpl/`.

## Sesión

1. `POST /api/auth/login` comprueba usuario y contraseña (BCrypt) y devuelve un JWT en una cookie `httpOnly`. El JavaScript no puede leerla, así que un XSS no puede robar el token.
2. En cada petición, `JwtAuthenticationFilter` lee la cookie, valida firma y caducidad y carga el usuario. Admite también `Authorization: Bearer` para clientes sin navegador.
3. `POST /api/auth/logout` borra la cookie.

El servidor no guarda sesiones. El token lleva una huella de la contraseña con la que se emitió: al cambiarla, los anteriores dejan de valer en todos los dispositivos.

## CSRF

El navegador envía la cookie solo, así que las peticiones que cambian datos llevan además la cabecera `X-XSRF-TOKEN` con el valor de la cookie `XSRF-TOKEN`. `/api/auth/**` queda fuera porque aún no hay sesión.

## Registro

Exige un código de invitación (`AUTH_REGISTER_INVITATION_CODE`). Sin código configurado está cerrado. El error es el mismo si falta, si falla o si está cerrado.

## Contraseñas

- Mínimo 10 caracteres, sin las más comunes ni el nombre de usuario (`PoliticaContrasena`).
- Un administrador puede poner una temporal a quien la olvide; para ello tiene que dar la suya.

## Límite de intentos

| Dónde | Cuenta por | Por defecto |
|---|---|---|
| `LoginRateLimitFilter` | IP, en login y registro | 10 en 5 minutos |
| `LoginFailureLimiter` | Cuenta de usuario, venga de donde venga | 20 fallos en 5 minutos |

Los contadores están en memoria: con varias réplicas habría que moverlos a un almacén común.

## Permisos

- Todo `/api/**` salvo `/api/auth/**` exige sesión. `/api/admin/**` y la gestión de incidencias exigen `ROLE_ADMIN`.
- Cada servicio comprueba que el recurso es del usuario. `AislamientoTest` lo prueba con dos usuarios.

## Secretos

- En Render, en las variables de entorno. En local, en `.env.properties`, que git ignora.
- Cada entorno tiene su propio `JWT_TOKEN`: si lo compartieran, una sesión de pruebas valdría en producción.
- Un secreto que haya llegado a un commit se da por perdido: se cambia, no basta con borrarlo del fichero.

## Usuarios de demostración

Solo se crean con `app.demo-users.enabled=true` y las contraseñas que se den en `app.demo-users.admin-password` y `app.demo-users.user-password`. En producción no se activan.
