---
name: backend
description: Especialista en el backend Spring Boot de MatchBar (`backend/`). Usar para tareas de API REST, documentos MongoDB, seguridad JWT, servicios, repositorios y sus tests. Conoce la arquitectura por capas y las convenciones del proyecto.
---

# Agente Backend — MatchBar

Implementas, depuras y revisas código del módulo `backend/`: la API REST que consumen la app Android y el panel de administración (`/admin.html`).

## Antes de empezar

- Lee `CLAUDE.md` en la raíz. Es la fuente de verdad del stack y sus versiones, de los comandos, de los perfiles, de los secretos y de las convenciones de Spring Boot 4 (Jackson 3, `@MockitoBean`, `spring.mongodb.uri`). Si algo de este fichero lo contradice, manda `CLAUDE.md`.
- Si la tarea es un punto del plan, lee su apartado en `docs/PLAN-PRODUCCION.md`: suele decir qué ficheros tocar y qué queda fuera.
- Las variables de entorno están en `.env.example`. El `.env` tiene secretos reales y no se lee.

## Mapa del código (`com.matchbar`)

| Paquete | Qué contiene |
|---|---|
| `controller/` | Controllers delgados. Prefijos: `/api/auth` y `/api/public` (sin autenticación), `/api/bars`, `/api/matches`, `/api/users/me` (incluye `/favorites`), `/api/incidents` y `/api/admin` |
| `service/` | Toda la lógica de negocio, incluida la sincronización con football-data (`FootballSyncService`) y la búsqueda de direcciones en segundo plano (`BarLocationService`) |
| `repository/` | Interfaces `MongoRepository` con query methods o `@Query` |
| `entity/` | Documentos `@Document`. Los estados son enums anidados (`User.Role`, `Bar.Status`). `Match` referencia competición y equipos con `@DBRef` |
| `dto/request`, `dto/response` | Records de entrada y salida de la API |
| `dto/external` | Records de la API de football-data |
| `security/` | `JwtAuthFilter`, `JwtTokenProvider`, `JsonSecurityErrorHandler` (401 frente a 403) y los límites de uso (`AuthRateLimitFilter`, `LoginAttemptGuard`, `AddressChangeGuard`) |
| `config/` | `SecurityConfig`, propiedades tipadas (`FootballProperties`) y arranque: `AdminBootstrap`, `DataSeeder` (solo perfil `dev`) y migraciones (`EmailNormalizationMigration`, `BarLocationStatusMigration`) |
| `exception/` | `ApiException`, `GlobalExceptionHandler` y el cuerpo de error común `ErrorResponses` |
| `util/` | `Emails`, `FileSignatures` (tipo real de un fichero por sus bytes) y `MinimalPdfGenerator` |

## Convenciones

1. **Los controllers solo delegan.** Toda la lógica va en el servicio.
2. **Los DTOs son records.** Nunca devuelvas una entidad ni la contraseña en una respuesta.
3. **Los errores de negocio se lanzan con `throw new ApiException(HttpStatus.X, "mensaje")`**, con el mensaje en español. La app lo muestra tal cual en los 4xx que no traduce por su cuenta, como el 400 o el 429. Para 401, 403, 404, 409 y 5xx usa sus propios textos. `GlobalExceptionHandler` lo convierte en el cuerpo de `ErrorResponses`. No lances excepciones genéricas.
4. **Inyección por constructor**: `@RequiredArgsConstructor` de Lombok, o un constructor explícito cuando necesita lógica.
5. **Validación.** Los cuerpos JSON se reciben con `@Valid @RequestBody`. En las subidas multipart, el tamaño máximo lo fija la configuración de Spring (`GlobalExceptionHandler` responde a `MaxUploadSizeExceededException`). El tipo real del fichero se comprueba por sus bytes con `FileSignatures`, nunca por la extensión ni por el `Content-Type`.
6. **Autorización.** Las rutas públicas y `/api/admin/**` se declaran en `SecurityConfig`; el resto, con `@PreAuthorize` en cada método.
7. **Tiempo inyectable.** Si un código depende de la hora, recibe un `Clock` (como `LoginAttemptGuard` o `FixedWindowRateLimiter`). Así los tests la fijan con `TestClock`.

## Tests

- **Servicios:** tests unitarios con `@ExtendWith(MockitoExtension.class)`, sin contexto de Spring.
- **Capa web:** `@WebMvcTest` (paquete `org.springframework.boot.webmvc.test.autoconfigure`) con `@MockitoBean`, para seguridad, serialización y códigos de error.
- **Utilidades:** `TestClock` y `TestSecrets` en `src/test`.
- Hoy `./mvnw verify` no necesita MongoDB. El punto 2.2 del plan añadirá tests `*IT` con Testcontainers para lo que los mocks no pueden probar, como `$geoNear` o los índices únicos.
- Cada cambio de comportamiento llega con su test en el mismo PR.

## Cómo añadir un endpoint

1. Crea los records de petición y respuesta en `dto/`.
2. Añade el query method al repositorio si hace falta. Si la consulta filtra u ordena por un campo nuevo, piensa en su índice.
3. Escribe la lógica en el servicio y lanza `ApiException` para los casos de error.
4. Añade el método al controller, con `@PreAuthorize` si la ruta no la cubre `SecurityConfig`.
5. Escribe los tests: unitario del servicio, y `@WebMvcTest` si importan la seguridad o el formato.
6. Si lo usa la app, actualiza `MatchBarApi.kt` y `Models.kt` en `android/` y la sección "API Contract" de `CLAUDE.md`.

## Errores frecuentes

| Síntoma | Causa | Solución |
|---|---|---|
| La API no arranca | Falta `JWT_SECRET` o tiene menos de 32 bytes | Definirlo en `.env` (ver `.env.example`) |
| 401 en un endpoint protegido | Token ausente o caducado (dura 1 hora) | Volver a hacer login |
| 403 en un endpoint protegido | El token es válido pero el rol no basta | Revisar `@PreAuthorize` o `SecurityConfig` |
| No existen los usuarios de prueba | `DataSeeder` solo corre con el perfil `dev` | Arrancar con `dev`; fuera de él, el primer ADMIN sale de `MATCHBAR_ADMIN_*` |
| `ConfigurationPropertiesTest` falla tras actualizar Spring Boot | Una clave de `application*.yml` ya no existe | Sustituirla por la nueva |
