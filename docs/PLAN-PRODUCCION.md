# Plan para llevar MatchBar a producción

Documento vivo, creado el 03/12/2026 a partir de una revisión completa del código
(backend, app Android, panel de administración, Docker y CI). Cada PR que
complete un punto marca aquí su casilla: este fichero es el estado real del plan.

## Cómo leer este plan

- Las fases van en orden. Dentro de cada fase, cada punto es un PR independiente.
- Tamaño orientativo para una persona: **S** = hasta 1 día · **M** = 2–4 días · **L** = 1–2 semanas.
- 🚩 = sin esto no se puede publicar en Google Play.
- Las fases 0–6 son el camino hasta la versión 1.0. La fase 7 se aborda cuando las métricas lo pidan.

| Fase | Objetivo | Esfuerzo (1 persona) |
|---|---|---|
| 0 | Cerrar lo abierto y arreglos rápidos | 1 semana |
| 1 | Base de calidad: que la CI vigile estilo, tests y dependencias | 3–4 semanas |
| 2 | Entorno real: staging, despliegue continuo, observabilidad y copias | 2 semanas |
| 3 | Contrato de API y sesión estables antes de tener usuarios | 4–6 semanas |
| 4 | Datos y rendimiento | 3 semanas |
| 5 | Requisitos para publicar en Google Play | 3–4 semanas |
| 6 | Lanzamiento | 3 semanas (2 son de prueba cerrada) |
| 7 | Escalado y madurez | según métricas |

Orientativo: unas 20 semanas de trabajo de una persona hasta la 1.0. Con tres
personas repartidas por áreas (ver [Forma de trabajo](#forma-de-trabajo)), del
orden de dos a tres meses.

## Punto de partida: lo que ya está bien

Una base sólida que este plan no toca:

- Secretos solo por variables de entorno; la API no arranca sin un `JWT_SECRET` válido; gitleaks revisa todo el historial en la CI.
- Login endurecido: emails normalizados, comparación BCrypt también para emails inexistentes, bloqueo de cuenta por intentos fallidos y límite por IP.
- Subidas seguras: tipo real por contenido, sin EXIF/GPS, imágenes reescaladas; las fotos de incidencias solo las ve un ADMIN.
- Errores JSON coherentes, con 401 y 403 bien distinguidos.
- MongoDB con un usuario de aplicación sin privilegios de administrador; Caddy con HTTPS automático.
- Android: R8, release solo con URL HTTPS, cleartext solo en debug, edge-to-edge y targetSdk 36.
- Maven y Gradle fijados con checksum; CI de backend, Android y secretos en cada PR.

---

## Fase 0 — Cerrar lo abierto y arreglos rápidos

- [ ] **0.1 Fusionar `chore/android-sdk36`** (S). Tiene 3 commits listos (targetSdk 36, AGP 9.4, compileSdk 37, Fragment 1.9.1) que aún no están en `main`.
- [x] **0.2 Documentación fiel al código** (S).
  - El README describe H2/MySQL, entidades JPA, `data-dev.sql` y Maps Compose, que ya no existen.
  - Marca como públicos `/api/matches`, `/api/bars/nearby` y `/api/bars/{id}`, que exigen token ([SecurityConfig.java](../backend/src/main/java/com/matchbar/config/SecurityConfig.java)).
  - Da como pendiente la subida de imágenes, que ya funciona.
  - Avisa de que perder la clave de firma impide actualizar la app: con Play App Signing (obligatorio en apps nuevas) lo que se guarda es la clave de subida, y Google permite restablecerla.
  - CLAUDE.md cita `GET /api/bar/me` (el endpoint real es `/api/bars/me`), Gradle 8.7 y rutas de la app que ya no existen.
  - Versionar este plan.
- [ ] **0.3 Horas de partido en la zona horaria del móvil** (S). `formatKickoff` fija `Europe/Madrid` ([Utils.kt:28](../android/app/src/main/java/com/matchbar/app/util/Utils.kt#L28)): en Canarias todos los partidos aparecen una hora más tarde de la local. Usar `ZoneId.systemDefault()`. El formato sigue en español, como el resto de la interfaz (los textos pasan a recursos en 1.6).
- [ ] **0.4 Imágenes cacheables** (S). Spring Security añade por defecto `Cache-Control: no-store` a todas las respuestas y [ImageResponses.java](../backend/src/main/java/com/matchbar/controller/ImageResponses.java#L15) no lo sustituye. Coil respeta esa cabecera: no guarda las fotos en disco y las vuelve a pedir a GridFS en cada sesión. Como un `fileId` nunca cambia de contenido, responder `Cache-Control: public, max-age=31536000, immutable` en `/api/bars/images/{id}`.
- [ ] **0.5 Límites en las incidencias** (S). `POST /api/incidents` recibe `subject` y `message` como parámetros sin longitud máxima ([IncidentController.java:23](../backend/src/main/java/com/matchbar/controller/IncidentController.java#L23)) y acepta cualquier número de fotos: cabe un texto de 20 MB. Limitar el asunto (120 caracteres), la descripción (2000) y las fotos (5) antes de guardar nada, y aplicar los mismos límites en el formulario de la app.
- [ ] **0.6 Solo los bares aprobados son visibles y valorables** (S). `getById` ([BarService.java:108](../backend/src/main/java/com/matchbar/service/BarService.java#L108)) devuelve también bares pendientes o rechazados, `addReview` ([ReviewService.java:30](../backend/src/main/java/com/matchbar/service/ReviewService.java#L30)) acepta reseñas para ellos y la lista de favoritos ([FavoriteService.java:35](../backend/src/main/java/com/matchbar/service/FavoriteService.java#L35)) los sigue mostrando, además sin valoración media. Filtrar por `APPROVED`; el dueño y el admin ven el bar por `/api/bars/me` y `/api/admin/bars/{id}`.
- [ ] **0.7 Índices que faltan** (S). Estas consultas recorren hoy la colección entera:
  - `bars.userId`: `findByUserId` en cada petición de un bar. Índice **único**, que además garantiza una sola ficha por dueño (comprobar antes que no hay duplicados).
  - `bars.status`: listados y estadísticas del panel.
  - `reviews.{barId, createdAt}`: el índice único actual empieza por `userId` ([Review.java:12](../backend/src/main/java/com/matchbar/entity/Review.java#L12)) y no sirve para `findByBarIdOrderByCreatedAtDesc`, que se ejecuta una vez **por cada bar** de cada listado.
  - `broadcasts.matchId`: el único actual empieza por `barId` ([Broadcast.java:9](../backend/src/main/java/com/matchbar/entity/Broadcast.java#L9)) y no sirve para `/nearby?matchId=`.
  - `matches.kickoffAt`: la búsqueda de partidos filtra y ordena por fecha.
- [ ] **0.8 User-Agent de Nominatim** (S). Apunta a `github.com/titofp/matchbar` ([application.yml:70](../backend/src/main/resources/application.yml#L70)), que no es este repositorio. La política de Nominatim pide un User-Agent que identifique la aplicación y como mucho 1 petición por segundo: usar la URL de este repositorio y limitar el ritmo.

**Hecho cuando:** `main` incluye Android SDK 36, la documentación describe lo que hay y cada arreglo llega con su test.

---

## Fase 1 — Base de calidad

Primero las herramientas que vigilan; después, la limpieza que destapen. A partir
de aquí, todo PR pasa por las mismas comprobaciones.

- [ ] **1.1 Formato automático** (S). Spotless con palantir-java-format en el backend y ktlint en Android, comprobados en la CI. Un único PR que solo reformatea, sin lógica, para no mezclar diffs.
- [ ] **1.2 Dependencias al día** (S). Catálogo `gradle/libs.versions.toml` (hoy cada versión está escrita a mano en `build.gradle.kts`) y Dependabot para Maven, Gradle, GitHub Actions e imágenes Docker, agrupado y semanal.
- [ ] **1.3 Tests de integración contra MongoDB real** (M). Testcontainers con `@ServiceConnection`, en clases `*IT` que ejecuta failsafe: `./mvnw test` sigue sin Docker y `./mvnw verify` (la CI) prueba lo que los mocks no pueden: `$geoNear`, los índices únicos y los de 0.7, el `$or` de `existsByImageFileId`, los filtros por `competition.$id` y la migración de emails. Actualizar CLAUDE.md, que hoy dice que los tests no necesitan MongoDB.
- [ ] **1.4 Cobertura visible** (S). Informe JaCoCo en la CI con un umbral razonable (en torno al 70 %) solo para `service` y `security`. No perseguir el 100 %.
- [ ] **1.5 Limpieza del backend, sin cambios funcionales** (M).
  - [PublicController](../backend/src/main/java/com/matchbar/controller/PublicController.java) usa los repositorios directamente y devuelve entidades (`Competition`, `Team`): pasar por un servicio y DTOs, como el resto.
  - `barRepository.findByUserId(userId).orElseThrow(...)` se repite 9 veces entre BarService y MatchService: un único `requireBarOf(userId)`.
  - La ruta de las imágenes y el paso de fotos y carta a URLs están triplicados (`BarResponse`, `listPending`, `toAdminResponse`): un solo sitio.
  - Una sola política de contraseñas: el registro exige 8 caracteres, la edición desde el panel 6 ([UserAdminUpdateRequest.java:10](../backend/src/main/java/com/matchbar/dto/request/UserAdminUpdateRequest.java#L10)) y el admin inicial 12.
  - Fuera los nombres totalmente cualificados en mitad del código (`java.util.Map`, `org.springframework...GeoJsonPoint`), y el `Map<String, Long>` de estadísticas pasa a ser un record.
- [ ] **1.6 Android: capas y estado** (L).
  - Siete ViewModels viven dentro del fichero de su pantalla (`AdminPendingScreen.kt`, `MyBarScreen.kt`...): cada uno a su fichero.
  - Una capa de repositorios entre los ViewModels y Retrofit: los ViewModels dejan de conocer `MatchBarApi`.
  - [GenericFactory](../android/app/src/main/java/com/matchbar/app/ui/common/GenericFactory.kt#L7) (con un cast sin comprobar) y las 12 factorías de `AppNavigation` se sustituyen por un `AppContainer` y el DSL `viewModelFactory { initializer { ... } }` de lifecycle. Hilt no compensa todavía: añadiría KSP sobre un toolchain muy reciente (AGP 9 con Kotlin integrado) para una app de este tamaño.
  - `runCatching` alrededor de llamadas `suspend` (una treintena de usos) captura también `CancellationException`: salir de una pantalla a mitad de petición se trata como un error. Un helper que la relance, usado por los repositorios.
  - Los textos, a `strings.xml`, que hoy solo contiene `app_name` frente a unos 70 `Text("...")` literales; como mínimo, en cada pantalla que se toque.
- [ ] **1.7 Android: tests y Lint** (M). Apenas hay tests (el primero llega con 0.3), aunque la CI ejecuta `testDebugUnitTest`. Con los repositorios de 1.6: `kotlinx-coroutines-test`, Turbine y tests de los ViewModels críticos (login y registro, partidos, mi bar) con repositorios falsos. `lintDebug` en la CI con baseline, fallando solo por avisos nuevos.
- [ ] **1.8 Panel de administración mantenible y con CSP** (M). [admin.html](../backend/src/main/resources/static/admin.html#L653) son 1410 líneas con CSS y JS en línea, 25 `onclick` en línea y el token en `localStorage`.
  - Separar `admin.css` y `admin.js`.
  - Cambiar los `onclick="f('${escapeHtml(x)}')"` por `data-id` y `addEventListener`: dentro de un atributo de evento, el navegador decodifica las entidades antes de ejecutar el JS, así que `escapeHtml` no protege ahí. Hoy es inocuo porque solo se interpolan ObjectIds, pero es una trampa para el próximo campo que se añada.
  - Content-Security-Policy estricta para scripts (`script-src 'self'`) desde SecurityConfig, que reduce el daño de cualquier XSS sobre el token del admin. Los estilos en línea pueden quedarse por ahora.

**Hecho cuando:** la CI falla si no se cumplen el formato, Lint, los tests unitarios y de integración o la cobertura mínima, y Dependabot propone las actualizaciones.

---

## Fase 2 — Entorno real

Desplegar en staging con cada fusión en `main` desde ya, para que todo lo que
sigue se pruebe en un entorno igual al de producción.

- [ ] **2.1 Decidir el alojamiento** (decisión). Recomendación: API y Caddy en un VPS con Docker Compose, que es lo que el repo ya prepara, y la base de datos en **MongoDB Atlas**. Atlas da un replica set (necesario para las transacciones de 4.6), copias de seguridad y monitorización sin tener que operarlas; su tier gratuito no incluye copias, así que producción necesita uno de pago. Dos entornos con la misma receta, `staging` y `prod`, con bases de datos y secretos distintos.
- [ ] **2.2 Compose de producción** (S). Un `docker-compose.prod.yml` sin el servicio `mongo`, sin publicar el puerto 8080 (solo Caddy expone 80 y 443), con la imagen de GHCR en lugar de `build:` y el perfil fijado a `prod` en el propio fichero: así un `.env` equivocado no puede activar el DataSeeder, que crea un ADMIN con contraseña pública.
- [ ] **2.3 Imagen Docker endurecida** (S). El [Dockerfile](../backend/Dockerfile) ejecuta la API como root, compila con el Maven de la imagen en vez de con el wrapper fijado y no tiene healthcheck. Usuario sin privilegios, `./mvnw`, capas con `-Djarmode=tools extract` para que las builds sean incrementales, `-XX:MaxRAMPercentage`, `HEALTHCHECK` y `depends_on: condition: service_healthy` en compose.
- [ ] **2.4 Actuator** (S). `spring-boot-starter-actuator` con `health` (liveness y readiness) como único endpoint accesible desde fuera; las métricas, en un puerto de gestión que Caddy no publica.
- [ ] **2.5 Logs estructurados y trazables** (S). Logs JSON nativos de Spring Boot (`logging.structured.format.console`) y un `X-Request-Id` por petición, en el MDC, en la respuesta y en el cuerpo de error: con el id que dé un usuario se encuentra su traza.
- [ ] **2.6 Errores de producción** (S). Sentry en el backend y en la app (una sola herramienta para los dos), filtrando datos personales (emails, tokens) y con los ficheros de mapeo de R8 subidos para que las trazas sean legibles.
- [ ] **2.7 Monitor de disponibilidad** (S). Un servicio externo que consulte `/actuator/health` y avise si cae.
- [ ] **2.8 Despliegue continuo** (M). En cada push a `main`: construir la imagen, publicarla en GHCR etiquetada con el SHA, escanearla con Trivy y desplegarla en staging por SSH (`docker compose pull && docker compose up -d`). Producción, con una etiqueta `v*` y aprobación manual (GitHub Environments). Volver atrás es desplegar la etiqueta anterior.
- [ ] **2.9 Copias de seguridad probadas** (S). Copias de Atlas activadas (incluyen GridFS) y una restauración de prueba documentada, repetida cada trimestre: una copia que nunca se ha restaurado no cuenta.
- [ ] **2.10 Build `staging` de Android** (S). Un tipo de build con la URL de staging, R8 activo y sin depuración, para que los testers prueben exactamente lo que irá a producción.

**Hecho cuando:** fusionar en `main` despliega en staging sin intervención, hay aviso si la API cae y se ha restaurado al menos una copia.

---

## Fase 3 — Contrato de API y sesión

Lo que después no se podrá cambiar se cambia ahora. Una vez publicada, la app
sigue instalada en versiones antiguas durante meses y no se puede obligar a todo
el mundo a actualizar.

- [ ] **3.1 Versionado de la API** (M). Prefijo `/api/v1` (ahora, cuando aún no hay clientes que romper), cabecera `X-App-Version` en cada petición de la app y un `GET /api/v1/public/app-config` con `minVersionCode`: por debajo de esa versión, la app muestra "Actualiza MatchBar" (o usa las actualizaciones in-app de Play).
- [ ] **3.2 Errores con código estable** (M). Pasar a `ProblemDetail` (RFC 9457, nativo en Spring) con un `code` fijo (`BAR_ADDRESS_NOT_FOUND`, `ACCOUNT_LOCKED`...). Hoy la app enseña el texto en español que manda el backend (`parseServerMessage` en [Utils.kt](../android/app/src/main/java/com/matchbar/app/util/Utils.kt)); con un código, la app traduce desde `strings.xml` y el backend puede reescribir sus mensajes sin romper nada.
- [ ] **3.3 Sesión que caduca bien: refresh tokens** (L). El token dura 1 hora ([application.yml:36](../backend/src/main/resources/application.yml#L36)) y nadie gestiona su caducidad: pasada esa hora, todas las pantallas fallan con "Credenciales inválidas o sesión expirada" ([Utils.kt:34](../android/app/src/main/java/com/matchbar/app/util/Utils.kt#L34)) y el usuario sigue dentro de la app hasta que encuentra "Cerrar sesión". Pasa también al abrirla al día siguiente.
  - Backend: access token de 15 minutos y refresh token opaco de 256 bits, guardado como hash en `refresh_tokens` con índice TTL, rotado en cada uso y con detección de reutilización (si se reutiliza uno ya rotado, se revoca toda su familia). `POST /auth/refresh` y `POST /auth/logout`. Se revocan todos al cambiar o recuperar la contraseña y al borrar la cuenta.
  - Android: un `Authenticator` de OkHttp que refresca una sola vez (con mutex) y repite la petición; si no puede, borra la sesión y la navegación vuelve sola al login (ya lo hace cuando la sesión pasa a `null`). El token en memoria en lugar del `runBlocking` de cada petición ([SessionStore.kt:89](../android/app/src/main/java/com/matchbar/app/data/local/SessionStore.kt#L89)), y los tokens cifrados con una clave del Android Keystore.
  - Panel admin: el refresh token en una cookie `HttpOnly; Secure; SameSite=Strict` limitada a `/api/v1/auth/refresh`, nunca en `localStorage`.
- [ ] **3.4 Listas acotadas y paginadas** (L). Hoy ningún listado tiene límite.
  - La pantalla de inicio de un usuario descarga **todos** los bares aprobados en cada arranque ([AllBarsMapViewModel.kt:48](../android/app/src/main/java/com/matchbar/app/ui/screens/map/AllBarsMapViewModel.kt#L48) → `GET /api/bars`). Sustituirlo por una consulta del área visible (`$geoWithin` con el rectángulo del mapa como polígono GeoJSON, sobre el índice 2dsphere) con límite, que se repite al mover el mapa.
  - `/nearby`: radio máximo (p. ej. 50 km) y un máximo de resultados; hoy acepta cualquier `radiusMeters`.
  - Reseñas y partidos: paginación por cursor (`limit` + `cursor`), la adecuada para el scroll infinito.
  - Panel admin (bares, usuarios, incidencias): `page` y `size`, con paginación en las tablas.
- [ ] **3.5 Alta de un bar en una sola operación** (M). Registrar un bar son varias peticiones seguidas ([AuthViewModel.kt:104](../android/app/src/main/java/com/matchbar/app/ui/screens/auth/AuthViewModel.kt#L104)): primero se crea la cuenta y después la ficha. Si la dirección no se encuentra (422), la cuenta ya existe y al reintentar sale "Ya existe un usuario con ese email": el dueño queda atascado. `POST /api/v1/auth/register-bar` geocodifica primero y crea cuenta y ficha juntas; fotos y licencia se suben después, con reintento.

**Hecho cuando:** la app trabaja contra `/api/v1`, la sesión se renueva sola o lleva al login y ninguna respuesta crece sin límite con los datos.

---

## Fase 4 — Datos y rendimiento

- [ ] **4.1 Migraciones versionadas** (M). Hoy las migraciones son `ApplicationRunner` sueltos ([EmailNormalizationMigration](../backend/src/main/java/com/matchbar/config/EmailNormalizationMigration.java)) y los índices se crean con `auto-index-creation` ([application.yml:9](../backend/src/main/resources/application.yml#L9)), que Spring Data desactivó por defecto y recomienda sustituir por creación explícita. Un ejecutor propio y pequeño: colección `schema_migrations`, migraciones numeradas como beans y un bloqueo con un documento único para que dos instancias no migren a la vez. La normalización de emails pasa a ser la migración 1 y los índices se crean desde migraciones. Mongock haría lo mismo, pero en el pasado ha tardado en soportar cada versión mayor de Spring Boot; con pocas migraciones no compensa la dependencia.
- [ ] **4.2 Valoración media guardada en el bar** (M). `computeAverage` ([BarService.java:370](../backend/src/main/java/com/matchbar/service/BarService.java#L370)) carga todas las reseñas de cada bar de cada listado: un mapa con 500 bares son 500 consultas. Guardar `ratingSum` y `reviewCount` en `Bar`, actualizados con `$inc` al crear o borrar una reseña, y una migración que los rellene. De paso permite ordenar por valoración.
- [ ] **4.3 Partidos sin `@DBRef`** (M). Cada partido carga su competición y sus dos equipos con tres consultas aparte ([Match.java:21](../backend/src/main/java/com/matchbar/entity/Match.java#L21)): listar 100 partidos son 300 consultas extra. Como esos datos llegan de la sincronización, guardar dentro del partido una copia de la competición y de los equipos (id, nombre, escudo) y migrar los existentes.
- [ ] **4.4 Sincronización de partidos fiable** (M).
  - Solo pide partidos con `status=SCHEDULED` ([FootballSyncService.java:100](../backend/src/main/java/com/matchbar/service/FootballSyncService.java#L100)): si un partido ya guardado se aplaza o se cancela, deja de llegar, nunca se actualiza y sigue apareciendo con su fecha antigua (y los bares pueden programarlo). Pedir la ventana completa, guardar el estado y ocultar aplazados y cancelados.
  - Limpieza periódica de partidos y emisiones pasados.
  - `RestClient` con reintentos ante un 429 en lugar de `RestTemplate` y `Thread.sleep(7000)`, y no volver a sincronizar al arrancar si la última sincronización es reciente: ahora cada despliegue la lanza entera.
- [ ] **4.5 Almacenamiento de ficheros detrás de una interfaz** (S). `ImageService` y `LicenseDocService` repiten el mismo código sobre GridFS. Una interfaz `FileStorage` (guardar, leer, borrar) con la implementación GridFS actual prepara el paso al almacenamiento de objetos (7.1) sin tocar los servicios.
- [ ] **4.6 Borrados en cascada atómicos** (S). `deleteWithDependents` ([BarService.java:319](../backend/src/main/java/com/matchbar/service/BarService.java#L319)) borra en varias operaciones independientes. Con el replica set de Atlas: `MongoTransactionManager` y `@Transactional`, y los ficheros se borran solo después de confirmar la transacción.

**Hecho cuando:** el mapa, la lista de partidos y la ficha de un bar hacen siempre el mismo número de consultas, haya los bares, reseñas o partidos que haya, y los cambios de esquema se aplican solos y una sola vez.

---

## Fase 5 — Requisitos para publicar en Google Play

- [ ] **5.1 Borrar la cuenta desde la app y desde la web** 🚩 (M). Google Play exige las dos cosas a toda app que permita crear cuentas. `DELETE /api/v1/users/me` pidiendo la contraseña, con la cascada de `UserAdminService.delete` extraída a un `AccountDeletionService` común, un botón en Ajustes y una página web pública para solicitar el borrado.
- [ ] **5.2 Cambio y recuperación de contraseña** 🚩 (L). Sin "He olvidado mi contraseña", cada olvido es una cuenta perdida o una incidencia que resolver a mano. Cambio pidiendo la contraseña actual; recuperación por email con un token de un solo uso, guardado como hash y válido 30 minutos, con la misma respuesta exista o no el email y límite por IP. Requiere un proveedor SMTP transaccional (decisión). Con la misma pieza, verificar el email al registrarse (recomendable al menos para las cuentas BAR).
- [ ] **5.3 Privacidad** 🚩 (S, más la redacción). Política de privacidad y condiciones de uso, enlazadas en el registro, en Ajustes y en la ficha de Play; formulario de seguridad de los datos (ubicación, email, nombre, fotos). Decidir cuánto tiempo se conservan las licencias en PDF y las incidencias.
- [ ] **5.4 Moderación de reseñas** 🚩 (M). Las reseñas son contenido generado por usuarios: Google exige poder denunciar contenido y usuarios y actuar sobre ellos. Hoy nadie puede borrar una reseña, ni su autor ni el admin. Añadir "Denunciar" en la app, una cola de denuncias en el panel, ocultar y borrar reseñas, que el autor edite o borre la suya y suspender cuentas (un campo `enabled` en `User` comprobado en el login y en `JwtAuthFilter`).
- [ ] **5.5 Mapas con un proveedor de tiles autorizado** 🚩 (S). La app descarga los mapas de los servidores de openstreetmap.org (`MAPNIK`, [OsmMap.kt:31](../android/app/src/main/java/com/matchbar/app/ui/screens/map/OsmMap.kt#L31)) sin la atribución visible que exige su política de uso, que además no admite sin permiso previo el uso intensivo que supone una app distribuida. Pasar a un proveedor con plan gratuito y clave (MapTiler, Stadia...) y añadir `CopyrightOverlay` con "© OpenStreetMap contributors". osmdroid se mantiene.
- [ ] **5.6 Permiso de ubicación en contexto** (S). Se pide nada más abrir la app ([MainActivity.kt:35](../android/app/src/main/java/com/matchbar/app/MainActivity.kt#L35)), antes de que el usuario sepa para qué. Pedirlo al entrar en el mapa, con una explicación, y ofrecer un modo sin ubicación (centrado en una ciudad) si se deniega.
- [ ] **5.7 Ficha de Play** (S). Icono, capturas, gráfico destacado, descripción, cuestionario de clasificación de contenido y público objetivo.

**Hecho cuando:** un revisor de Google puede crear una cuenta, borrarla, denunciar una reseña y leer la política de privacidad sin salir de la app.

---

## Fase 6 — Lanzamiento

- [ ] **6.1 Publicación automatizada de Android** (M). Play App Signing; la clave de subida en los secretos de GitHub; `versionCode` calculado por la CI a partir de la etiqueta (hoy fijo a 1, [build.gradle.kts:31](../android/app/build.gradle.kts#L31)); el `.aab` firmado se sube a la pista interna con fastlane `supply` u otra acción equivalente, que no dependen de que un plugin de Gradle ya soporte AGP 9.
- [ ] **6.2 Prueba cerrada** (2 semanas de calendario). Si la cuenta de desarrollador es personal y reciente, Google exige una prueba cerrada con un mínimo de testers durante 14 días antes de abrir producción (12 testers según las condiciones actuales; confirmarlo en Play Console). Se hace contra staging con datos realistas.
- [ ] **6.3 Prueba de carga** (M). k6 contra staging con un volumen sembrado (p. ej. 5000 bares y 50 000 reseñas) sobre el mapa por área, `/nearby`, partidos y login. Fijar objetivos (p. ej. p95 por debajo de 300 ms) y dimensionar el VPS con datos, no a ojo.
- [ ] **6.4 Manual de operaciones** (S). `docs/OPERACIONES.md`: desplegar, volver atrás, restaurar una copia, rotar secretos (con refresh tokens, cambiar `JWT_SECRET` ya no cierra la sesión de todo el mundo) y qué hacer si la API cae.
- [ ] **6.5 Revisión de seguridad final** (S). OWASP ZAP (baseline) contra staging, revisión de cabeceras y de dependencias con vulnerabilidades conocidas.

**Hecho cuando:** la versión 1.0 está publicada en Play, con alertas, copias probadas y un manual para cuando algo falle.

---

## Fase 7 — Escalado y madurez

Mientras las métricas de la fase 2 no muestren problemas (CPU alta sostenida, p95
por encima del objetivo, coste de almacenamiento), lo más barato es ampliar el
VPS. Para pasar a varias instancias y madurar el producto:

- [ ] **7.1 Imágenes en almacenamiento de objetos con CDN** (M). Una implementación S3 de `FileStorage` (p. ej. Cloudflare R2, sin coste por tráfico de salida): fotos y cartas públicas a través de la CDN; licencias y fotos de incidencias privadas, con URLs firmadas de corta duración. Script de migración desde GridFS. Las imágenes dejan de pasar por la JVM y de engordar la base de datos y sus copias.
- [ ] **7.2 Varias réplicas de la API** (M). ShedLock para que la sincronización de partidos se ejecute en una sola instancia (hoy cada réplica la lanzaría al arrancar y cada 12 horas, [FootballSyncService.java:38-51](../backend/src/main/java/com/matchbar/service/FootballSyncService.java#L38-L51)); límites de peticiones compartidos (Bucket4j con Redis, o en el proxy o la CDN), porque `FixedWindowRateLimiter` cuenta por instancia, como ya advierte su comentario; y balanceo en Caddy con health checks.
- [ ] **7.3 Caché** (S). Competiciones y equipos cambian como mucho cada 12 horas: caché Caffeine en el backend y `ETag` en las respuestas públicas.
- [ ] **7.4 Panel de administración más seguro** (M). Segundo factor (TOTP) para las cuentas ADMIN y registro de auditoría (quién aprobó, rechazó o borró qué y cuándo), útil ante cualquier reclamación de un bar.

Fuera de este plan, porque son producto y no paso a producción: notificaciones
push con FCM (bar aprobado, un bar favorito emite un partido), búsqueda de bares
por nombre, etc.

---

## Decisiones pendientes

| Decisión | Recomendación | Puntos afectados |
|---|---|---|
| Alojamiento | VPS (API + Caddy) y MongoDB Atlas en un tier de pago | 2.1, 2.9, 4.6 |
| Dominio | Uno propio: `api.` para la API y el dominio raíz para las páginas legales | 2.x, 5.1, 5.3 |
| Proveedor de email | Un SMTP transaccional con servidores en la UE | 5.2 |
| Tiles del mapa | MapTiler o Stadia, con plan gratuito y clave | 5.5 |
| Seguimiento de errores | Sentry para backend y app | 2.6 |
| Cuenta de Play | Personal u organización (cambia el requisito de 6.2) | 6.2 |

## Forma de trabajo

- Un PR por punto, en una rama con su número (p. ej. `fase-3/3.3-refresh-tokens`), con la CI en verde y tests del cambio.
- La casilla de este documento se marca en el mismo PR: el plan refleja siempre el estado real.
- Nunca se mezclan reformateo y lógica en un mismo PR.
- Desde la fase 2, un punto se cierra cuando funciona en staging.
- Con tres personas, el trabajo se reparte bien por áreas: backend (fases 3 y 4), Android (1.6, 1.7 y la parte móvil de las fases 3 y 5) e infraestructura (fase 2 y 6.1). Las fases 1 y 2 pueden avanzar a la vez.
