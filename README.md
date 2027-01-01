# YouFinance · Backend

API REST de **YouFinance**, una aplicación de finanzas personales: cuentas, movimientos, gastos recurrentes, deudas, inversiones, presupuestos y evolución del patrimonio.

![Java](https://img.shields.io/badge/Java_21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_4-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring_Security-6DB33F?style=flat-square&logo=springsecurity&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=flat-square&logo=mysql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-CC0200?style=flat-square&logo=flyway&logoColor=white)
[![Tests](https://github.com/Jodrix15/youFinance-back/actions/workflows/tests.yml/badge.svg)](https://github.com/Jodrix15/youFinance-back/actions/workflows/tests.yml)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat-square&logo=docker&logoColor=white)

> [!NOTE]
> El frontend está en **[youfinance-front](https://github.com/Jodrix15/youfinance-front)**.

## Índice

- [Funcionalidades](#funcionalidades)
- [Tecnologías](#tecnologías)
- [Arquitectura](#arquitectura)
- [Cómo ejecutarlo](#cómo-ejecutarlo)
- [Tests](#tests)
- [Seguridad](#seguridad)
- [Entornos y despliegue](#entornos-y-despliegue)
- [Documentación](#documentación)

## Funcionalidades

| Módulo | Qué hace |
|---|---|
| Autenticación | Registro por invitación, login y logout con JWT; perfil, contraseña y preferencias del usuario |
| Cuentas | Cuentas bancarias y de inversión, con su saldo y rendimiento |
| Movimientos | Ingresos, gastos y transferencias, clasificados por categoría, e importación desde CSV |
| Gastos recurrentes | Pagos periódicos con fecha de inicio y de fin |
| Deudas | Préstamos por tipo, con su cuota, lo pendiente y el pago desde una cuenta |
| Inversiones | Activos con su precio y evolución |
| Presupuestos | Límites de gasto por categoría |
| Dashboard | Patrimonio neto, flujo de caja, gastos por categoría y evolución histórica |
| Trofeos | Metas por hábitos (ahorro, colchón, deudas…), con rango y puntos |

El patrimonio de cualquier día pasado se calcula con los movimientos, el historial de valores de las inversiones y los pagos de las deudas.

## Tecnologías

| Capa | Tecnología |
|---|---|
| Lenguaje | Java 21 |
| Framework | Spring Boot 4 (Web, Data JPA, Validation) |
| Seguridad | Spring Security + JWT (jjwt) |
| Base de datos | MySQL, con migraciones de Flyway |
| Utilidades | Lombok |
| Despliegue | Docker y Render |

## Arquitectura

```mermaid
flowchart LR
    F[youfinance-front] -- HTTP + cookie de sesión --> C[Controllers]
    C --> S[Services]
    S --> R[Repositories]
    R --> DB[(MySQL)]
    SCH[Scheduler] --> S
```

```
src/main/java/com/example/finanzas/
├── config/        Seguridad, límites de acceso y errores
├── controller/    Endpoints REST (/api/...)
├── dto/           Objetos de entrada y salida
├── model/         Entidades JPA
├── repository/    Acceso a datos
├── scheduler/     Foto periódica del patrimonio
└── service/       Lógica de negocio
```

Las migraciones de la base de datos están en `src/main/resources/db/migration/` y se aplican solas al arrancar.

## Cómo ejecutarlo

**Requisitos:** Java 21 y una base de datos MySQL.

En la rama `local`:

1. Crea en MySQL una base de datos vacía llamada `finanzas`. Las tablas las crea Flyway.
2. Copia `.env.properties.example` como `.env.properties` y rellena los valores. Git lo ignora.
3. Arranca la aplicación:

   ```bash
   ./mvnw spring-boot:run
   ```

La API queda en `http://localhost:8080`.

## Tests

```bash
./mvnw test
```

Los de `src/test/.../api` arrancan la app entera contra un MySQL de usar y tirar y se saltan si no lo hay. Para ejecutarlos, define `TEST_DATASOURCE_URL` con una base cuyo nombre acabe en `_test`, por ejemplo `jdbc:mysql://127.0.0.1:3306/finanzas_test`, y `TEST_DATASOURCE_PASSWORD`. GitHub Actions los pasa todos en cada subida.

## Seguridad

- Sesión en una cookie `httpOnly` y protección CSRF. Cambiar la contraseña cierra las demás sesiones.
- Registro cerrado salvo con código de invitación.
- Límite de intentos por IP y por cuenta.
- Cada usuario solo accede a sus datos, y hay tests que lo comprueban.

El detalle está en [`docs/seguridad.md`](docs/seguridad.md).

## Entornos y despliegue

| Rama | Entorno | Dónde |
|---|---|---|
| `develop` | Pruebas (UAT) | Render |
| `main` | Producción | Render |
| `local` | Desarrollo en local | Tu ordenador |

La configuración de Render está en `render.yaml`. Los secretos no se suben al repositorio: se configuran en el panel de Render.

| Variable | Para qué |
|---|---|
| `DATASOURCE_URL` | Base de datos, sin el prefijo `jdbc:` (`mysql://host:puerto/base?sslMode=REQUIRED`) |
| `DATASOURCE_USERNAME`, `DATASOURCE_PASSWORD` | Acceso a la base de datos |
| `JWT_TOKEN` | Clave de las sesiones, distinta en cada entorno: `openssl rand -base64 32` |
| `EXPIRATION_TOKEN` | Duración de la sesión en milisegundos |
| `CORS_ALLOWED_ORIGINS` | Dominios del front |
| `AUTH_COOKIE_SECURE`, `AUTH_COOKIE_SAME_SITE` | Atributos de la cookie |
| `AUTH_REGISTER_INVITATION_CODE` | Código para registrarse. Sin valor, el registro queda cerrado |

## Documentación

- Modelo entidad-relación: [`docs/modelo_er.mermaid`](docs/modelo_er.mermaid)
- Seguridad: [`docs/seguridad.md`](docs/seguridad.md)
- Apuntes de controllers en Spring: [`docs/apuntes_spring_controllers.html`](docs/apuntes_spring_controllers.html)

---

🤖 Desarrollado con ayuda de [Claude](https://claude.ai) como asistente de programación.
