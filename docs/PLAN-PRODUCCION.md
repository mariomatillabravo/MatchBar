# Plan para llevar MatchBar a producción

Documento vivo, creado el 03/12/2026 a partir de una revisión completa del código
(backend, app Android, panel de administración, Docker y CI) y revisado el
22/12/2026. Cada PR que complete un punto marca aquí su casilla: este fichero es
el estado real del plan.

## Cómo leer este plan

- Las fases van en orden. Dentro de cada fase, cada punto es un PR independiente.
- Si un punto necesita otro, lo dice al final con «Necesita».
- Tamaño orientativo para una persona: **S** = hasta 1 día · **M** = 2–4 días · **L** = 1–2 semanas.
- 🚩 = sin esto no se puede publicar en Google Play.
- Las fases 0–7 son el camino hasta la versión 1.0. La fase 8 se aborda cuando las métricas lo pidan.
- El código se cita por fichero y nombre de clase o método, nunca por número de línea: las líneas se mueven con cada cambio.

| Fase | Objetivo | Esfuerzo (1 persona) |
|---|---|---|
| 0 | Cerrar lo abierto y arreglos rápidos | hecha |
| 1 | Formato, errores que ya existen y protección del repositorio | 1–3 semanas |
| 2 | Base de calidad: que la CI vigile estilo, tests y dependencias | 3–6 semanas |
| 3 | Entorno real: staging, despliegue continuo, observabilidad y copias | 2–4 semanas |
| 4 | Datos y rendimiento | 1–3 semanas |
| 5 | API v1 y app, función a función | 5–10 semanas |
| 6 | Requisitos para publicar en Google Play | 2–5 semanas |
| 7 | Lanzamiento | 2–3 semanas, más 2 de prueba cerrada |
| 8 | Escalado y madurez | según métricas |

Orientativo, sumando los tamaños: entre 16 y 34 semanas de trabajo de una persona
hasta la 1.0. Con tres personas repartidas por áreas (ver
[Forma de trabajo](#forma-de-trabajo)), bastante menos.

### Fechas que no dependen de nosotros

| Fecha | Qué cambia | Puntos |
|---|---|---|
| 01/02/2027 | Las cuentas de Play ya existentes deben declarar si actúan como comerciante; las nuevas lo hacen al crearse | 6.4 |
| Abril de 2027 | Google Play exige adaptarse a plegables y pantallas grandes para publicar o actualizar | 6.5 |
| 31/07/2027 | Fin del soporte de Spring Boot 4.1 (según endoflife.date) | 2.1 |
| Agosto de 2027 | Google Play exige `targetSdk` 37 | 6.5 |
| 31/08/2027 | Fin del soporte de MongoDB 7.0 | 3.1 |

## Punto de partida: lo que ya está bien

Una base sólida que este plan no toca:

- Secretos solo por variables de entorno; la API no arranca sin un `JWT_SECRET` válido; gitleaks revisa todo el historial en la CI.
- Login endurecido: emails normalizados, comparación BCrypt también para emails inexistentes, bloqueo de cuenta por intentos fallidos y límite por IP.
- Subidas con comprobación del tipo real por contenido y sin EXIF/GPS; las fotos de incidencias solo las ve un ADMIN.
- Errores JSON coherentes, con 401 y 403 bien distinguidos.
- MongoDB con un usuario de aplicación sin privilegios de administrador; Caddy con HTTPS automático.
- Android: R8, release solo con URL HTTPS, cleartext solo en debug, edge-to-edge y targetSdk 36.
- Maven y Gradle fijados con checksum; CI de backend, Android y secretos en cada PR.

---

## Fase 0 — Cerrar lo abierto y arreglos rápidos

- [x] **0.1 Fusionar `chore/android-sdk36`** (S). targetSdk 36, AGP 9.4, compileSdk 37 y Fragment 1.9.1.
- [x] **0.2 Documentación fiel al código** (S).
  - El README describe H2/MySQL, entidades JPA, `data-dev.sql` y Maps Compose, que ya no existen.
  - Marca como públicos `/api/matches`, `/api/bars/nearby` y `/api/bars/{id}`, que exigen token ([SecurityConfig.java](../backend/src/main/java/com/matchbar/config/SecurityConfig.java)).
  - Da como pendiente la subida de imágenes, que ya funciona.
  - Avisa de que perder la clave de firma impide actualizar la app: con Play App Signing (obligatorio en apps nuevas) lo que se guarda es la clave de subida, y Google permite restablecerla.
  - CLAUDE.md cita `GET /api/bar/me` (el endpoint real es `/api/bars/me`), Gradle 8.7 y rutas de la app que ya no existen.
  - Versionar este plan.
- [x] **0.3 Horas de partido en la zona horaria del móvil** (S). `formatKickoff` fija `Europe/Madrid` ([Utils.kt](../android/app/src/main/java/com/matchbar/app/util/Utils.kt)): en Canarias todos los partidos aparecen una hora más tarde de la local. Usar `ZoneId.systemDefault()`. El formato sigue en español, como el resto de la interfaz.
- [x] **0.4 Imágenes cacheables** (S). Spring Security añade por defecto `Cache-Control: no-store` a todas las respuestas y [ImageResponses.java](../backend/src/main/java/com/matchbar/controller/ImageResponses.java) no lo sustituye. Coil respeta esa cabecera: no guarda las fotos en disco y las vuelve a pedir a GridFS en cada sesión. Como un `fileId` nunca cambia de contenido, responder `Cache-Control: public, max-age=31536000, immutable` en `/api/bars/images/{id}`.
- [x] **0.5 Límites en las incidencias** (S). `POST /api/incidents` recibe `subject` y `message` como parámetros sin longitud máxima ([IncidentController.java](../backend/src/main/java/com/matchbar/controller/IncidentController.java)) y acepta cualquier número de fotos: cabe un texto de 20 MB. Limitar el asunto (120 caracteres), la descripción (2000) y las fotos (5) antes de guardar nada, y aplicar los mismos límites en el formulario de la app.
- [x] **0.6 Solo los bares aprobados son visibles y valorables** (S). `getById` ([BarService.java](../backend/src/main/java/com/matchbar/service/BarService.java)) devuelve también bares pendientes o rechazados, `addReview` ([ReviewService.java](../backend/src/main/java/com/matchbar/service/ReviewService.java)) acepta reseñas para ellos y la lista de favoritos ([FavoriteService.java](../backend/src/main/java/com/matchbar/service/FavoriteService.java)) los sigue mostrando, además sin valoración media. Filtrar por `APPROVED`; el dueño y el admin ven el bar por `/api/bars/me` y `/api/admin/bars/{id}`.
- [x] **0.7 Índices que faltan** (S). Estas consultas recorren hoy la colección entera:
  - `bars.userId`: `findByUserId` en cada petición de un bar. Índice **único**, que además garantiza una sola ficha por dueño (comprobar antes que no hay duplicados).
  - `bars.status`: listados y estadísticas del panel.
  - `reviews.{barId, createdAt}`: el índice único actual empieza por `userId` ([Review.java](../backend/src/main/java/com/matchbar/entity/Review.java)) y no sirve para `findByBarIdOrderByCreatedAtDesc`, que se ejecuta una vez **por cada bar** de cada listado.
  - `broadcasts.matchId`: el único actual empieza por `barId` ([Broadcast.java](../backend/src/main/java/com/matchbar/entity/Broadcast.java)) y no sirve para `/nearby?matchId=`.
  - `matches.kickoffAt`: la búsqueda de partidos filtra y ordena por fecha.
- [x] **0.8 User-Agent de Nominatim** (S). Apunta a `github.com/titofp/matchbar` ([application.yml](../backend/src/main/resources/application.yml)), que no es este repositorio. La política de Nominatim pide un User-Agent que identifique la aplicación y como mucho 1 petición por segundo: usar la URL de este repositorio y limitar el ritmo.

**Hecho cuando:** `main` incluye Android SDK 36, la documentación describe lo que hay y cada arreglo llega con su test.

---

## Fase 1 — Formato, errores que ya existen y protección del repositorio

Primero el formato, para que los arreglos que siguen no se mezclen con cambios de
estilo. Después, los errores que la revisión del 22/12/2026 encontró en el código
actual: todos caben en un PR pequeño y ninguno debe llegar a staging.

- [x] **1.1 Formato automático** (S). Spotless con palantir-java-format en el backend y ktlint en Android, comprobados en la CI. Un único PR que solo reformatea, sin lógica, para no mezclar diffs.
- [x] **1.2 Repositorio protegido** (S). Hoy se puede hacer push directo a `main` o fusionar con la CI en rojo.
  - Reglas para `main`: PR obligatorio, los tres trabajos de la CI en verde y sin `force push`. Exigir la aprobación de otra persona cuando haya quien revise.
  - Borrar las ramas al fusionarlas. El punto 0.2 se quedó fuera de `main` porque su PR se fusionó en una rama que ya se había integrado.
  - Activar secret scanning con push protection y las alertas de Dependabot.
  - Añadir `SECURITY.md` (cómo avisar de un fallo de seguridad) y la licencia que se decida, y quitar `EJECUTAR.MD`, que repite parte del README.
- [x] **1.3 Buscar una dirección no puede parar la API** (M). [MinIntervalThrottle](../backend/src/main/java/com/matchbar/util/MinIntervalThrottle.java) (0.8) esperaba su turno dentro del hilo de la petición y sin tiempo máximo: unos 200 cambios de dirección a la vez, aunque fueran de una sola cuenta, dejaban la API sin responder a nadie.
  - El bar se guarda al momento y [BarLocationService](../backend/src/main/java/com/matchbar/service/BarLocationService.java) busca su dirección aparte, de una en una. La cola son los propios bares (`locationStatus`), así que sobrevive a un reinicio, y si el buscador falla se reintenta solo.
  - El dueño ve en «Mi bar» si su dirección está situada o hay que corregirla. El admin ve el punto en el panel y no puede aprobar un bar sin situar.
  - Cinco cambios de dirección al día por dueño.
- [ ] **1.4 Nada de bares sin aprobar** (S). 0.6 ocultó su ficha, pero `ReviewService.listByBar` y `MatchService.upcomingByBar` siguen devolviendo sus reseñas y partidos. Responder 404, igual que la ficha.
- [ ] **1.5 No borrar un fichero antes de tener el nuevo** (S). `BarService.replaceLicense` borra la licencia antigua antes de validar la nueva: si el fichero no es válido, el bar se queda sin ninguna. Al quitar fotos ocurre algo parecido: se borra el fichero antes de guardar el bar. El orden correcto es validar, guardar y borrar al final.
- [ ] **1.6 Fotos que no agoten la memoria** (S). [ImageSanitizer](../backend/src/main/java/com/matchbar/service/ImageSanitizer.java) admite 40 megapíxeles y decodifica la imagen entera antes de reducirla: unos 280 MB por foto (calculado, no medido) y sin límite de fotos a la vez. Leer el JPEG ya reducido, limitar cuántas se procesan en paralelo y aplicar a las WEBP, que hoy se sirven sin decodificar, el mismo máximo de tamaño a partir de su cabecera.
- [ ] **1.7 Límites que no se puedan saltar** (M).
  - `AuthRateLimitFilter.limiterFor` compara la URL tal como llega: escrita de otra forma (`/api/auth/%72egister`), el límite por IP no se aplica. Comparar la ruta ya decodificada, como hace Spring MVC, con un test que lo compruebe.
  - `LoginAttemptGuard` cuenta los fallos solo por email: cualquiera que sepa el email del admin puede dejarlo fuera. Contar por email e IP, con un umbral más alto para el email en conjunto.
  - Una contraseña de más de 72 bytes hace fallar a BCrypt y devuelve un 500. Validar los bytes y responder 400.
  - Un usuario puede enviar incidencias sin límite: poner una cuota diaria.
- [ ] **1.8 App: sesión sin pasar por el login** (S). `AppNavigation` no distingue «todavía no he leído la sesión» de «no hay sesión», así que monta el login durante un instante y reutiliza el mismo `NavController` para los dos grafos. Por eso la app se cierra al girar el móvil con la sesión iniciada, en cualquier pantalla (confirmado el 23/12/2026 con Android 12): al recrearse, intenta restaurar la pantalla en la que estaba dentro del grafo del login, que no la contiene (`IllegalStateException: Restoring the Navigation back stack failed`).
  - Un estado con tres casos (cargando, sin sesión, con sesión) y un `NavController` por grafo.
  - Probar en un móvil el giro, el cambio de tema del sistema y la vuelta a la app después de que Android la cierre en segundo plano: debe seguir en la misma pantalla.
- [ ] **1.9 App: del partido a los bares que lo emiten** (S). Es la función principal y hoy no se puede usar: `NearbyBarsScreen` existe, pero nadie llama a `Routes.map()` desde que el commit `27778ef` quitó el clic de los partidos. Recuperar `onMatchClick` en `MatchesScreen` y mostrar un mensaje claro cuando ningún bar cercano emite el partido.
- [ ] **1.10 App: errores que no se escondan** (S). El aviso inferior llama a `clearMessages()`, que borra también el error de carga: la ficha del bar se queda en blanco sin botón de reintento, y a un dueño con la red caída se le dice «Aún no has creado tu ficha de bar». Separar el error de carga, que permanece con su botón de reintentar, de los avisos de un solo uso. En el mapa general, recargar al conceder el permiso de ubicación y no mezclar los partidos de dos bares si se pulsan seguidos.
- [x] **1.11 Fuera la administración de la app** (S). Al entrar con una cuenta ADMIN se abre «Bares pendientes», que falla siempre que hay alguno: `pendingBars()` espera campos que `PendingBarResponse` no envía, y además no enseña la licencia. `/admin.html` ya permite aprobar y rechazar viéndola. Quitar la pantalla con su ruta, su ViewModel y sus llamadas a la API; si entra un ADMIN, la app le indica que use el panel web.

**Hecho cuando:** cada arreglo del backend tiene un test que falla sin él, los de la app se han probado en un móvil o en un emulador, desde un partido se llega a los bares que lo emiten y `main` no admite cambios con la CI en rojo.

---

## Fase 2 — Base de calidad

Las herramientas que vigilan van antes que los cambios grandes: los tests de la
app se escriben antes de reorganizarla, para saber que sigue haciendo lo mismo.

- [ ] **2.1 Dependencias al día** (S). Catálogo `gradle/libs.versions.toml` (hoy cada versión está escrita a mano en `build.gradle.kts`) y Dependabot para Maven, Gradle, GitHub Actions e imágenes Docker, agrupado y semanal. Último parche de Spring Boot 4.1, y pasar a 4.2 antes de que 4.1 se quede sin soporte. CodeQL y la revisión de dependencias en la CI.
- [ ] **2.2 Tests de integración contra MongoDB real** (M). Testcontainers con `@ServiceConnection`, en clases `*IT` que ejecuta failsafe: `./mvnw test` sigue sin Docker y `./mvnw verify` (la CI) prueba lo que los mocks no pueden: `$geoNear`, los índices únicos y los de 0.7, el `$or` de `existsByImageFileId`, los filtros por `competition.$id`, la cola de direcciones de 1.3 y las migraciones (emails y ubicación de los bares).
  - Un test que arranque la aplicación entera: hoy ninguno lo hace.
  - El contenedor, con `.withReplicaSet()`: en Testcontainers 2 no es el valor por defecto y sin él no hay transacciones que probar.
  - Actualizar CLAUDE.md, que hoy dice que los tests no necesitan MongoDB.
- [ ] **2.3 Cobertura visible** (S). Informe JaCoCo en la CI con un umbral razonable (en torno al 70 %) solo para `service` y `security`. No perseguir el 100 %.
- [ ] **2.4 Limpieza del backend, sin cambios funcionales** (M).
  - [PublicController](../backend/src/main/java/com/matchbar/controller/PublicController.java) usa los repositorios directamente y devuelve entidades (`Competition`, `Team`): pasar por un servicio y DTOs, como el resto.
  - `barRepository.findByUserId(userId).orElseThrow(...)` se repite en casi todos los métodos del dueño de `BarService` y `MatchService`: un único `requireBarOf(userId)`.
  - La ruta de las imágenes y el paso de fotos y carta a URLs están triplicados (`BarResponse`, `listPending`, `toAdminResponse`): un solo sitio.
  - Una sola política de contraseñas: el registro exige 8 caracteres, la edición desde el panel 6 ([UserAdminUpdateRequest](../backend/src/main/java/com/matchbar/dto/request/UserAdminUpdateRequest.java)) y el admin inicial 12.
  - Fuera los nombres totalmente cualificados en mitad del código (`java.util.Map`, `org.springframework...GeoJsonPoint`), y el `Map<String, Long>` de estadísticas pasa a ser un record.
- [ ] **2.5 Android: tests y Lint** (M). Solo hay dos tests, `FormatKickoffTest` (0.3) y `RoleTest` (1.11). `MatchBarApi` es una interfaz y 8 de los 11 ViewModels solo dependen de ella, así que se pueden probar tal como están.
  - `kotlinx-coroutines-test`, Turbine y tests que fijen lo que hacen hoy los ViewModels críticos (login y registro, partidos, mi bar). `SessionStore` necesita antes una interfaz.
  - MockWebServer con respuestas reales de la API, para comprobar que los modelos de la app las entienden: habría detectado el fallo de 1.11.
  - `lintDebug` en la CI con baseline, fallando solo por avisos nuevos.
- [ ] **2.6 Android: base común** (L). Necesita 2.5.
  - Seis ViewModels viven dentro del fichero de su pantalla (`MyBarScreen.kt`, `ProfileScreen.kt`...): cada uno a su fichero.
  - Una capa de repositorios entre los ViewModels y Retrofit: los ViewModels dejan de conocer `MatchBarApi`.
  - [GenericFactory](../android/app/src/main/java/com/matchbar/app/ui/common/GenericFactory.kt) (con un cast sin comprobar) y las 11 factorías de `AppNavigation` se sustituyen por un `AppContainer` y el DSL `viewModelFactory { initializer { ... } }` de lifecycle. Hilt no compensa todavía: añadiría KSP sobre un toolchain muy reciente (AGP 9 con Kotlin integrado) para una app de este tamaño.
  - `runCatching` alrededor de llamadas `suspend` (una treintena de usos) captura también `CancellationException`: salir de una pantalla a mitad de petición se trata como un error. Un helper que la relance, usado por los repositorios.
  - Una sola clase para subir imágenes en lugar de tres copias de `partFromUri`, que leen el fichero entero en el hilo principal: leer fuera de él y reducir la foto antes de enviarla.
  - Una sola clase para la ubicación, que hoy se pide desde dos ViewModels.
  - `collectAsStateWithLifecycle()` en lugar de los 15 `collectAsState()`.
  - Los textos pasan a `strings.xml`, que hoy solo contiene `app_name`, en cada pantalla que se toque a partir de aquí.
- [ ] **2.7 Panel de administración mantenible y con CSP** (M). [admin.html](../backend/src/main/resources/static/admin.html) son 1410 líneas con CSS y JS en línea, 25 `onclick` en línea y el token en `localStorage`.
  - Separar `admin.css` y `admin.js`.
  - Cambiar los `onclick="f('${escapeHtml(x)}')"` por `data-id` y `addEventListener`: dentro de un atributo de evento, el navegador decodifica las entidades antes de ejecutar el JS, así que `escapeHtml` no protege ahí. Hoy es inocuo porque solo se interpolan ObjectIds, pero es una trampa para el próximo campo que se añada.
  - Content-Security-Policy estricta para scripts (`script-src 'self'`) desde SecurityConfig, que reduce el daño de cualquier XSS sobre el token del admin. Los estilos en línea pueden quedarse por ahora.
  - Mostrar lo que hoy no aparece en ninguna lista: los bares rechazados y las cuentas BAR que aún no tienen ficha.

**Hecho cuando:** la CI falla si no se cumplen el formato, Lint, los tests unitarios y de integración o la cobertura mínima, y Dependabot propone las actualizaciones.

---

## Fase 3 — Entorno real

Desplegar en staging con cada fusión en `main`, para que todo lo que sigue se
pruebe en un entorno igual al de producción. Las migraciones y la sincronización
van antes que el despliegue automático porque las dos ocurren al arrancar.

- [ ] **3.1 Decidir el alojamiento** (decisión). Recomendación: API y Caddy en un VPS con Docker Compose, que es lo que el repo ya prepara, y la base de datos en **MongoDB Atlas**, que da un replica set (necesario para las transacciones), copias de seguridad y monitorización sin tener que operarlas.
  - Dos entornos con la misma receta, `staging` y `prod`, con bases de datos y secretos distintos. Aquí se monta staging; producción, en la fase 7.
  - MongoDB **8.0** en todas partes, también en `docker-compose.yml`: 7.0 se queda sin soporte en agosto de 2027.
  - Plan de Atlas: Flex (5 GB, copia diaria, sin garantía de servicio) puede bastar para staging, comprobando antes que admite transacciones y GridFS; para producción, M10 (unos 57 $ al mes, precio de EE. UU. consultado el 22/12/2026).
- [ ] **3.2 Migraciones versionadas** (M). Hoy las migraciones son `ApplicationRunner` sueltos ([EmailNormalizationMigration](../backend/src/main/java/com/matchbar/config/EmailNormalizationMigration.java)), que se ejecutan con el servidor ya aceptando conexiones, y los índices se crean con `auto-index-creation`, que Spring Data desactivó por defecto y recomienda sustituir por creación explícita.
  - Un ejecutor propio y pequeño: colección `schema_migrations`, migraciones numeradas como beans, ejecutadas antes de que el servidor acepte peticiones.
  - Un bloqueo con un documento único para que dos instancias no migren a la vez, con caducidad: si el proceso muere a medias, el siguiente arranque puede continuar.
  - La normalización de emails pasa a ser la migración 1; el estado de la ubicación de los bares (1.3), la 2; y los índices se crean desde migraciones.
  - Mongock está en retirada y su sucesor, Flamingock, es reciente: con pocas migraciones no compensa la dependencia.
  - Necesita 2.2.
- [ ] **3.3 Sincronización de partidos fiable** (M).
  - Fuera del arranque: [FootballSyncService](../backend/src/main/java/com/matchbar/service/FootballSyncService.java) sincroniza al iniciar con una pausa de 7 segundos por petición, y la API tarda al menos 84 segundos en darse por lista en cada despliegue. Guardar la fecha de la última sincronización y lanzarla en segundo plano solo si hace falta.
  - Solo pide partidos con `status=SCHEDULED`: si un partido ya guardado se aplaza o se cancela, deja de llegar, nunca se actualiza y sigue apareciendo con su fecha antigua (y los bares pueden programarlo). Pedir la ventana completa, guardar el estado y ocultar aplazados y cancelados.
  - Cada equipo guarda solo la primera competición con la que llegó: uno que juega LaLiga y Champions figura solo en una.
  - Limpieza periódica de partidos y emisiones pasados.
  - `RestClient` con reintentos ante un 429 en lugar de `RestTemplate` y `Thread.sleep`.
- [ ] **3.4 Compose de despliegue** (S). Un `docker-compose.prod.yml` sin el servicio `mongo`, sin publicar el puerto 8080 (solo Caddy expone 80 y 443), con la imagen de GHCR en lugar de `build:` y el perfil fijado a `prod` en el propio fichero: así un `.env` equivocado no puede activar el DataSeeder, que crea un ADMIN con contraseña pública. Fijar los tiempos de espera de MongoDB, que hoy son los del driver.
- [ ] **3.5 Imagen Docker endurecida** (S). El [Dockerfile](../backend/Dockerfile) ejecuta la API como root, compila con el Maven de la imagen en vez de con el wrapper fijado y no tiene healthcheck. Usuario sin privilegios, `./mvnw`, capas con `-Djarmode=tools extract` para que las builds sean incrementales, `-XX:MaxRAMPercentage`, `HEALTHCHECK` y `depends_on: condition: service_healthy` en compose.
- [ ] **3.6 Actuator** (S). `spring-boot-starter-actuator` con las métricas y el resto de endpoints en un puerto de gestión que Caddy no publica, y la salud en el puerto principal, que es el que de verdad atiende a los usuarios: `management.endpoint.health.probes.add-additional-paths=true` crea `/livez` y `/readyz`, que hay que permitir en SecurityConfig.
- [ ] **3.7 Logs estructurados y trazables** (S). Logs JSON nativos de Spring Boot (`logging.structured.format.console`) y un `X-Request-Id` por petición, en el MDC y en la respuesta: con el id que dé un usuario se encuentra su traza.
- [ ] **3.8 Errores de producción** (S). Sentry en el backend y en la app (una sola herramienta para los dos), filtrando datos personales (emails, tokens) y con los ficheros de mapeo de R8 subidos para que las trazas sean legibles. Crear la organización en la región de la UE, porque después no se puede cambiar. Enviar también los errores que la app captura, desde el helper de 2.6: con `runCatching`, Sentry no los vería.
- [ ] **3.9 Monitor de disponibilidad** (S). Un servicio externo que consulte `/readyz` y avise si cae. Necesita 3.6.
- [ ] **3.10 Despliegue continuo en staging** (M). En cada push a `main`: construir la imagen, publicarla en GHCR etiquetada con el SHA, escanearla con Trivy y desplegarla por SSH (`docker compose pull && docker compose up -d`). Volver atrás es desplegar la etiqueta anterior. Necesita 3.1, 3.2, 3.3, 3.4 y 3.5.
- [ ] **3.11 Copias de seguridad probadas** (S). Copias de Atlas activadas (incluyen GridFS) y una restauración de prueba documentada, repetida cada trimestre: una copia que nunca se ha restaurado no cuenta.
- [ ] **3.12 Build `staging` de Android** (S). Un tipo de build con la URL de staging, R8 activo, sin depuración y con su propio sufijo en el `applicationId`, para tenerlo instalado junto a la app definitiva. Con las mismas exigencias que release: URL HTTPS y firma. Es para las pruebas internas; la prueba cerrada se hace con la app definitiva (7.7).

**Hecho cuando:** fusionar en `main` despliega en staging sin intervención, hay aviso si la API cae y se ha restaurado al menos una copia.

---

## Fase 4 — Datos y rendimiento

Antes que la API v1: si primero se paginan las listas y después cambia la forma
de los datos, las mismas consultas se escriben dos veces.

- [ ] **4.1 Borrados en cascada atómicos** (M). `BarService.deleteWithDependents` borra en varias operaciones independientes. `MongoTransactionManager` y `@Transactional`, y los ficheros se borran solo después de confirmar la transacción. Atlas ya es un replica set, pero el MongoDB de `docker-compose.yml` no: convertirlo en uno de un solo nodo, que con autenticación necesita además un `keyFile`. Necesita 2.2.
- [ ] **4.2 Ediciones simultáneas que no se pisen** (S). `setStatus`, `createOrUpdateForUser` y el borrado de fotos leen el bar y lo guardan entero: si el admin aprueba mientras el dueño edita, uno de los cambios se pierde. Escribir solo los campos que cambian, como ya hacen las subidas de ficheros desde 1.3, y `@Version` con un 409 claro para la edición de la ficha. Que varias subidas a la vez tampoco superen el máximo de fotos.
- [ ] **4.3 Valoración media guardada en el bar** (M). `BarService.computeAverage` carga todas las reseñas de cada bar de cada listado: un mapa con 500 bares son 500 consultas. Guardar `ratingSum` y `reviewCount` en `Bar`, actualizados con `$inc` al crear o borrar una reseña, y una migración que los rellene. De paso permite ordenar por valoración. Necesita 3.2 y 4.2: sin ellas, guardar el bar entero pisaría el `$inc`.
- [ ] **4.4 Partidos sin `@DBRef`** (M). Cada partido carga su competición y sus dos equipos con tres consultas aparte ([Match](../backend/src/main/java/com/matchbar/entity/Match.java)): listar 100 partidos son 300 consultas extra. Como esos datos llegan de la sincronización, guardar dentro del partido una copia de la competición y de los equipos (id y nombre) y migrar los existentes. Los escudos no se copian y se deja de guardar su dirección: la app no los muestra. Necesita 3.2 y 3.3.
- [ ] **4.5 Almacenamiento de ficheros detrás de una interfaz** (S). `ImageService` y `LicenseDocService` repiten el mismo código sobre GridFS. Una interfaz `FileStorage` (guardar, leer, borrar) con la implementación GridFS actual prepara el paso al almacenamiento de objetos sin tocar los servicios.

**Hecho cuando:** el mapa, la lista de partidos y la ficha de un bar hacen siempre el mismo número de consultas, haya los bares, reseñas o partidos que haya, y los cambios de esquema se aplican solos y una sola vez.

---

## Fase 5 — API v1 y app, función a función

Lo que después no se podrá cambiar se cambia ahora. Una vez publicada, la app
sigue instalada en versiones antiguas durante meses y no se puede obligar a todo
el mundo a actualizar. Cada función se cierra entera, backend y app a la vez,
para tocar cada pantalla una sola vez: sesión, mapa, listas y reseñas.

- [ ] **5.1 Versionado de la API** (M). Prefijo `/api/v1` (ahora, cuando aún no hay clientes que romper), cabecera `X-App-Version` en cada petición de la app y un `GET /api/v1/public/app-config` con `minVersionCode`: por debajo de esa versión, la app muestra "Actualiza MatchBar" (o usa las actualizaciones in-app de Play).
  - Guardar en el repo la descripción OpenAPI de la v1 y compararla en la CI: un cambio incompatible hace fallar el PR.
  - Comprobar con un test que los límites de 1.7 siguen activos en las rutas nuevas.
- [ ] **5.2 Errores con código estable** (M). Pasar a `ProblemDetail` (RFC 9457, nativo en Spring) con un `code` fijo (`BAR_NOT_LOCATED`, `ACCOUNT_LOCKED`...) y el id de petición de 3.7. Hoy la app enseña el texto en español que manda el backend ([Utils.kt](../android/app/src/main/java/com/matchbar/app/util/Utils.kt)); con un código, la app traduce desde `strings.xml` y el backend puede reescribir sus mensajes sin romper nada.
- [ ] **5.3 Sesión que caduca bien: refresh tokens** (L). El token dura 1 hora y nadie gestiona su caducidad: pasada esa hora, todas las pantallas fallan con "Credenciales inválidas o sesión expirada" y el usuario sigue dentro de la app hasta que encuentra "Cerrar sesión". Pasa también al abrirla al día siguiente.
  - Backend: access token de 15 minutos y refresh token opaco de 256 bits, guardado como hash en `refresh_tokens` con índice TTL, rotado en cada uso y con detección de reutilización (si se reutiliza uno ya rotado, se revoca toda su familia). `POST /auth/refresh` y `POST /auth/logout`.
  - Campos `tokenVersion` y `enabled` en `User`, comprobados en `JwtAuthFilter`: cambiar la contraseña, suspender o borrar una cuenta corta la sesión al momento, sin esperar a que caduque el access token.
  - Android: un `Authenticator` de OkHttp que refresca una sola vez (con mutex) y repite la petición; si no puede, borra la sesión y la navegación vuelve sola al login. El token en memoria en lugar del `runBlocking` de cada petición (`SessionStore.currentTokenBlocking`), y los tokens cifrados con una clave del Android Keystore.
  - Panel admin: el refresh token en una cookie `HttpOnly; Secure; SameSite=Strict` limitada a `/api/v1/auth`, nunca en `localStorage`. Limitada solo a `/refresh` no llegaría al cerrar sesión.
  - Necesita 1.8, 3.2 y 5.1.
- [ ] **5.4 Alta de un bar en una sola operación** (M). Registrar un bar son varias peticiones seguidas ([AuthViewModel](../android/app/src/main/java/com/matchbar/app/ui/screens/auth/AuthViewModel.kt)): primero se crea la cuenta y después la ficha. Si la segunda falla (se corta la red, por ejemplo), la cuenta ya existe y al reintentar sale "Ya existe un usuario con ese email": el dueño queda atascado. `POST /api/v1/auth/register-bar` crea cuenta y ficha en una transacción, con la dirección pendiente de situar (1.3); fotos y licencia se suben después, con reintento. Lleva el mismo límite por IP que el registro. Necesita 1.3, 4.1 y 5.1.
- [ ] **5.5 Mapa con MapLibre y OpenFreeMap** 🚩 (M). osmdroid está archivado desde noviembre de 2024, y la app descarga los mapas de los servidores de openstreetmap.org sin la atribución visible que exige su política de uso. Los planes gratuitos de MapTiler y Stadia no sirven para una app publicada.
  - Librería: MapLibre Native dentro de un `AndroidView`, detrás de un composable propio para que las pantallas no dependan de ella. `maplibre-compose` sigue en beta.
  - Mapas: OpenFreeMap, gratis también para uso comercial y sin clave, pero sin garantía de servicio. La dirección del estilo llega en `app-config` (5.1), así que se puede cambiar de proveedor sin publicar una versión nueva.
  - Aspecto limpio, parecido al de Google Maps o Apple Maps: partir de un estilo de OpenFreeMap (Liberty o Bright en claro, Dark en oscuro), quitar lo que distrae de los bares (carreteras secundarias, otros negocios) y que siga el tema de la app. Comparar dos o tres en el móvil antes de elegir. Un estilo retocado hay que alojarlo: es un fichero JSON.
  - Mapa general a pantalla completa, sin la cabecera «Mapa de bares», con los iconos de la barra de estado legibles encima del mapa.
  - Colores, iconos de los bares y menú que encoge al mover el mapa, según [DISENO.md](DISENO.md). Los bares muy juntos se agrupan en un solo icono con su número.
  - Atribución visible en los dos mapas.
  - Alcance: cinco ficheros Kotlin (`OsmMap`, `MapMarkers`, `AllBarsMapScreen`, `NearbyBarsScreen` y `MatchBarApp`), el manifiesto y Gradle.
  - Necesita 5.1.
- [ ] **5.6 Bares del área visible y ubicación en contexto** (M). A continuación de 5.5, sobre las mismas pantallas.
  - La pantalla de inicio descarga **todos** los bares aprobados en cada arranque (`GET /api/bars`). Sustituirlo por una consulta del área visible (`$geoWithin` con el rectángulo del mapa como polígono GeoJSON, sobre el índice 2dsphere) con límite, que se repite al mover el mapa.
  - `/nearby`: validar latitud y longitud, y poner un radio máximo (p. ej. 50 km) y un máximo de resultados; hoy acepta cualquier valor.
  - El permiso se pide nada más abrir la app ([MainActivity](../android/app/src/main/java/com/matchbar/app/MainActivity.kt)), antes de que el usuario sepa para qué. Pedirlo al entrar en el mapa, con una explicación, y ofrecer un modo sin ubicación (centrado en una ciudad) si se deniega.
  - Centrar el mapa en el usuario al abrir la app y al volver al mapa desde otra pantalla; por eso no hace falta un botón de centrar.
  - Valorar pedir solo la ubicación aproximada: basta para buscar bares cerca, y desde `targetSdk` 37 la precisa exige justificarla ante Google.
- [ ] **5.7 Resto de listas acotadas y paginadas** (M). Hoy ningún listado tiene límite. Necesita 4.4 y 5.1.
  - Paginación por cursor (`limit` + `cursor`), la adecuada para el scroll infinito, en `/matches`, `/matches/scheduled`, `/bars/{id}/matches`, `/users/me/favorites` y `/users/me/reviews`; un máximo fijo en `/public/teams` y `/public/competitions`.
  - Panel admin (bares, pendientes, usuarios, incidencias): `page` y `size`, con paginación en las tablas.
  - Dos cosas de la app dependen hoy de recibir la lista entera y hay que resolverlas en el servidor: el filtro de 15 días de `BarMatchesScreen` y el corazón de favorito de la ficha, que descarga todos los favoritos.
- [ ] **5.8 Reseñas paginadas y moderadas** 🚩 (M). Las reseñas son contenido generado por usuarios: Google exige poder denunciar y bloquear contenido y usuarios desde la app y actuar sobre ellos. Hoy nadie puede borrar una reseña, ni su autor ni el admin.
  - "Denunciar" y "Bloquear usuario" en la app, y una cola de denuncias en el panel.
  - Ocultar y borrar reseñas desde el panel, suspender cuentas (`enabled`) y que el autor edite o borre la suya.
  - El formulario empieza sin estrellas marcadas y no deja enviar hasta elegir las tres notas. Hoy vienen puestas (4, 4 y 3), y quien no las toca publica una nota que no ha elegido.
  - Paginación por cursor, con el total a partir de `reviewCount`: la app cuenta hoy las que recibe.
  - Necesita 4.3 y 5.3.
- [ ] **5.9 Datos que pide el diseño** (M). El [diseño](DISENO.md) enseña cosas que la API aún no da. Necesita 5.1 y 5.6.
  - País o región de la competición en cada partido, para su bandera. Ya se guarda en `Competition.country`; falta devolverlo en `MatchResponse`.
  - Número de bares que emiten cada partido, contado en una sola consulta para toda la lista.
  - Importancia de los equipos, para elegir el partido destacado y el que enseña la hoja de un bar. Decidir de dónde sale: una lista propia y corta es lo más sencillo.
  - Buscador de bares y equipos por nombre, desde la lupa del mapa, con un máximo de resultados.
- [ ] **5.10 MCP para aficionados: informar** (M). Un servidor MCP permite que la IA de cada persona (Claude, ChatGPT...) consulte MatchBar: «¿dónde veo el Betis el sábado cerca de Triana?». La IA la pone y la paga quien pregunta; MatchBar solo publica una lista de herramientas.
  - Cuatro herramientas, todas de solo lectura: `buscar_partidos`, `buscar_bares`, `bares_que_emiten` (un partido y una zona) y `ver_bar` (ficha, próximos partidos y reseñas).
  - Dentro del backend, con Spring AI (la 2.0 es para Spring Boot 4.0 y 4.1; la 2.1, para 4.2). Las herramientas llaman a los mismos servicios que la API, así que heredan sus reglas y sus límites: solo bares aprobados y resultados acotados.
  - Sin cuenta: estos datos, que en la API exigen token, pasan a ser públicos por esta vía. Límite de uso global además del límite por IP, porque muchas consultas llegan desde los servidores de la IA y comparten dirección.
  - DTOs propios, sin el teléfono del dueño (`ownerPhone`) ni el nombre de quien escribe cada reseña.
  - Las reseñas y las descripciones las escriben desconocidos y pueden llevar instrucciones dirigidas a la IA: entregarlas marcadas como texto de terceros y con longitud máxima.
  - Tests de cada herramienta, una prueba real desde Claude contra staging y una guía corta en el README para conectarlo.
  - Necesita 3.10, 5.1, 5.6, 5.7 y 5.9.
- [ ] **5.11 El dueño elige su sitio en el mapa** (M). El dueño solo escribe su dirección, y el buscador puede entender otra: «Plaza Mayor 3, Salamanca» cae en Ciudad Rodrigo. Hoy depende de que el admin lo vea al aprobar el bar. Al darse de alta y en «Mi bar», la app sugiere direcciones mientras escribe; él elige una y confirma el punto en el mapa, moviéndolo si hace falta.
  - Sugerencias de [CartoCiudad](https://www.idee.es/resources/documentos/Cartociudad/CartoCiudad_ServiciosWeb.pdf), el callejero oficial: gratis también para uso comercial, citando la fuente. Nominatim prohíbe usarlo para sugerir. En lugar de Nominatim no sirve: probado el 27/12/2026, a veces devuelve otro sitio sin avisar.
  - Siempre a través de la API, con límite por cuenta y por IP: así se puede cambiar de proveedor sin publicar otra versión de la app.
  - Si no hay sugerencias, basta con escribir la dirección y la sitúa la cola de 1.3.
  - Necesita 1.3, 5.1 y 5.5.

**Hecho cuando:** la app trabaja contra `/api/v1`, la sesión se renueva sola o lleva al login, el mapa usa un proveedor autorizado, ninguna respuesta crece sin límite con los datos y una IA conectada por MCP responde dónde ver un partido.

---

## Fase 6 — Requisitos para publicar en Google Play

- [ ] **6.1 Cambio y recuperación de contraseña** 🚩 (L). Sin "He olvidado mi contraseña", cada olvido es una cuenta perdida o una incidencia que resolver a mano, y quien no puede entrar tampoco puede borrar su cuenta. Cambio pidiendo la contraseña actual; recuperación por email con un token de un solo uso, guardado como hash y válido 30 minutos, con la misma respuesta exista o no el email y límite por IP. Las dos cierran las demás sesiones. Requiere un proveedor SMTP transaccional (decisión). Con la misma pieza, verificar el email al registrarse (recomendable al menos para las cuentas BAR). Necesita 5.3.
- [ ] **6.2 Borrar la cuenta desde la app y desde la web** 🚩 (M). Google Play exige las dos cosas a toda app que permita crear cuentas. `DELETE /api/v1/users/me` pidiendo la contraseña, con la cascada de `UserAdminService.delete` extraída a un `AccountDeletionService` común, un botón en Ajustes y una página web pública que funcione sin reinstalar la app. Esa cascada conserva hoy las incidencias con los datos personales de quien las envió: borrarlas o anonimizarlas, y declarar lo que se conserve. Necesita 4.1 y 6.1.
- [ ] **6.3 Fotos y fichas de bar moderadas** 🚩 (M). El admin revisa el bar al aprobarlo, pero después el dueño puede cambiar la descripción, las fotos y la carta sin que nadie lo vea. Permitir denunciar un bar desde su ficha con la misma cola de 5.8, y avisar en el panel de los cambios en bares ya aprobados. Necesita 5.8.
- [ ] **6.4 Privacidad, condiciones y atribuciones** 🚩 (S, más la redacción).
  - Política de privacidad y condiciones de uso, enlazadas en el registro, en Ajustes y en la ficha de Play. Las condiciones se aceptan antes de publicar contenido y dicen qué no está permitido.
  - Formulario de seguridad de los datos (ubicación, email, nombre, fotos) y qué guarda Sentry fuera de la UE.
  - Cuánto tiempo se conservan las licencias en PDF y las incidencias.
  - Una pantalla "Acerca de" con las atribuciones obligatorias. Falta la de football-data.org: "Football data provided by the Football-Data.org API".
  - Declarar en Play Console si la cuenta actúa como comerciante; si lo hace, Google muestra también su teléfono y su dirección.
- [ ] **6.5 Plegables, pantallas grandes y accesibilidad** 🚩 (M). Desde abril de 2027, Google Play no dejará publicar ni actualizar una app que no se adapte a ellas.
  - Pantalla completa sin bandas, multiventana y estado conservado al girar o plegar. Hoy no hay ningún `rememberSaveable`: los formularios a medio rellenar se pierden al girar.
  - Tres capturas en un plegable, además de las de móvil.
  - Repasar la app con TalkBack y con letra grande: descripciones de los iconos, contraste y tamaño de los botones.
  - `targetSdk` 37 antes de agosto de 2027.
- [ ] **6.6 Diseño propio** (M). Dar a la app un aspecto reconocible, con el diseño elegido en [DISENO.md](DISENO.md), antes de hacer las capturas de 6.7.
  - Aplicarlo primero en `ui/theme` y en los componentes comunes; las pantallas, después y una a una.
  - Las pantallas que se rehacen en la fase 5 nacen ya con ese diseño, para no tocarlas dos veces.
  - Detalles vistos en la primera prueba en un móvil (23/12/2026):
    - Login: el teclado tapa «Entrar» y su tecla ✓ no envía el formulario. Que lo envíe, también en el registro.
    - Cuenta y Ajustes enseñan el rol interno (`USER`): mostrar «Usuario» o «Bar».
    - La liga española aparece como «Primera Division», sin tilde, tal como llega de football-data.org.
    - «Añadir partidos»: los botones «Añadir» y «Eliminar» llegan hasta los bordes de la tarjeta.
- [ ] **6.7 Ficha de Play y acceso para los revisores** 🚩 (S). Icono, capturas, gráfico destacado, descripción, cuestionario de clasificación de contenido y público objetivo. Una cuenta de demostración por cada rol visible en la app, que funcione siempre y sin códigos por email, con instrucciones en inglés: sin ella, Google no puede revisar la app.

**Hecho cuando:** un revisor de Google puede crear una cuenta, borrarla, denunciar una reseña y un bar, y leer la política de privacidad sin salir de la app.

---

## Fase 7 — Lanzamiento

La carga y la seguridad se prueban antes de la prueba cerrada, para no descubrir
un problema grave con los testers dentro.

- [ ] **7.1 Entorno de producción** (M). La misma receta que staging con su propio dominio, base de datos y secretos. Se despliega con una etiqueta `v*` y aprobación manual (GitHub Environments), con la misma imagen que ya pasó por staging. Primer ADMIN con `MATCHBAR_ADMIN_*`, copias activadas y restauradas una vez, monitor y alertas. Necesita 3.10 y 3.11.
- [ ] **7.2 Publicación automatizada de Android** (M). Play App Signing; la clave de subida en los secretos de GitHub; `versionCode` calculado por la CI a partir de la etiqueta (hoy fijo a 1); el `.aab` firmado se sube a la pista interna con fastlane `supply` u otra acción equivalente, que no dependen de que un plugin de Gradle ya soporte AGP 9. Confirmar antes el `applicationId` (`com.matchbar.app`): después de la primera subida no se puede cambiar.
- [ ] **7.3 Prueba de carga** (M). k6 contra staging con un volumen sembrado (p. ej. 5000 bares y 50 000 reseñas) sobre el mapa por área, `/nearby`, partidos y login. Fijar objetivos (p. ej. p95 por debajo de 300 ms) y dimensionar el VPS con datos, no a ojo.
- [ ] **7.4 Revisión de seguridad final** (S). OWASP ZAP (baseline) contra staging, revisión de cabeceras y de dependencias con vulnerabilidades conocidas.
- [ ] **7.5 Manual de operaciones** (S). `docs/OPERACIONES.md`: desplegar, volver atrás, restaurar una copia, rotar secretos (con refresh tokens, cambiar `JWT_SECRET` ya no cierra la sesión de todo el mundo) y qué hacer si la API cae.
- [ ] **7.6 Primeros bares reales** (decisión). Con el mapa vacío, la app no sirve de nada el primer día. Decidir en qué ciudad se empieza, quién contacta con los bares y cuántos hacen falta antes de abrirla al público.
- [ ] **7.7 Prueba cerrada** (2 semanas de calendario). Con el mismo `.aab` que se va a publicar y contra producción: probar otra app o contra staging no diría nada de la que llega a los usuarios. Las cuentas personales creadas después del 13/11/2023 necesitan 12 testers inscritos durante 14 días seguidos; conviene invitar a más, por si alguno se borra. Necesita 7.1, 7.2, 7.3 y 7.4.
- [ ] **7.8 Publicar la 1.0** (S). Salida gradual (p. ej. 10 %, 50 % y 100 %), vigilando Sentry y las métricas entre un paso y el siguiente.

**Hecho cuando:** la versión 1.0 está publicada en Play, con alertas, copias probadas y un manual para cuando algo falle.

---

## Fase 8 — Escalado y madurez

Mientras las métricas de la fase 3 no muestren problemas (CPU alta sostenida, p95
por encima del objetivo, coste de almacenamiento), lo más barato es ampliar el
VPS. Para pasar a varias instancias y madurar el producto:

- [ ] **8.1 Imágenes en almacenamiento de objetos con CDN** (M). Una implementación S3 de `FileStorage` (p. ej. Cloudflare R2, sin coste por tráfico de salida): fotos y cartas públicas a través de la CDN; licencias y fotos de incidencias privadas, con URLs firmadas de corta duración. Al borrar una foto, borrarla también de la CDN: se sirven como inmutables durante un año (0.4). Script de migración desde GridFS. Las imágenes dejan de pasar por la JVM y de engordar la base de datos y sus copias.
- [ ] **8.2 Varias réplicas de la API** (M). ShedLock para que la sincronización de partidos se ejecute en una sola instancia; límites compartidos (Bucket4j con Redis, o en el proxy o la CDN), porque `FixedWindowRateLimiter`, `LoginAttemptGuard` y `MinIntervalThrottle` cuentan por instancia; y balanceo en Caddy con health checks.
- [ ] **8.3 Caché** (S). Competiciones y equipos cambian como mucho cada 12 horas: caché Caffeine en el backend y `ETag` en las respuestas públicas.
- [ ] **8.4 Panel de administración más seguro** (M). Segundo factor (TOTP) para las cuentas ADMIN y registro de auditoría (quién aprobó, rechazó o borró qué y cuándo), útil ante cualquier reclamación de un bar.

El MCP de 5.10 crece aquí con las acciones. No depende de las métricas: se puede
abordar en cuanto la 1.0 esté publicada.

- [ ] **8.5 MCP para aficionados: cuenta y favoritos** (L). `mis_favoritos`, `guardar_favorito` y `quitar_favorito`, solo para el rol `USER`, como en la app.
  - Inicio de sesión con OAuth en una página de MatchBar: la IA nunca ve la contraseña. Consultar sigue sin exigir cuenta.
  - Permisos propios del MCP: su token solo sirve para estas herramientas, no para el resto de la API, y se corta al cambiar la contraseña o al suspender la cuenta (`tokenVersion` y `enabled`, de 5.3).
  - Una opción en la app para ver las IA conectadas y desconectarlas, y la política de privacidad al día.
  - Necesita 5.3 y 5.10.
- [ ] **8.6 MCP para dueños de bar: programar partidos** (M). `mis_partidos`, `programar_partidos` y `quitar_partidos`, solo para el rol `BAR` y solo sobre su propio bar: «programa todos los partidos del Betis de enero».
  - Quien pide la confirmación es MatchBar, no la IA (*elicitation* en MCP): el dueño ve la lista exacta de partidos y nada cambia hasta que acepta. Una confirmación para programar y dos para quitar.
  - Si la IA conectada no puede mostrar ese aviso, el cambio no se hace y se remite al dueño a la app. Comprobarlo en Claude y en ChatGPT antes de anunciarlo.
  - Máximo de partidos por petición, y tests de que sin confirmación no cambia nada.
  - Necesita 8.5.

Fuera de este plan, porque son producto y no paso a producción: notificaciones
push con FCM (bar aprobado, un bar favorito emite un partido), etc.

---

## Decisiones

### Tomadas

| Decisión | Resultado | Fecha | Puntos |
|---|---|---|---|
| Mapa | MapLibre Native con OpenFreeMap, en lugar de osmdroid y openstreetmap.org | 22/12/2026 | 5.5 |
| Del partido a los bares | Se recupera el acceso | 22/12/2026 | 1.9 |
| Administración | Solo en el panel web; se quita de la app | 22/12/2026 | 1.11 |
| Escudos de los equipos | De momento no se muestran, solo los nombres: usarlos exige permiso de sus titulares | 22/12/2026 | 4.4 |
| Diseño visual | La propuesta C, con el verde como color de la marca. Colores, tipografía, pantallas y animaciones, en [DISENO.md](DISENO.md) | 26/12/2026 | 5.5, 5.6, 5.9, 6.6 |
| MCP: para quién | Para los usuarios, no para administrar: primero aficionados y después dueños de bar | 27/12/2026 | 5.10, 8.5, 8.6 |
| MCP: qué puede hacer | Informar sin cuenta; con cuenta, favoritos (aficionado) y programar o quitar partidos (dueño). Nunca borrar cuentas, bares ni reseñas | 27/12/2026 | 5.10, 8.5, 8.6 |
| MCP: confirmación | La pide MatchBar, no la IA: una para programar y dos para quitar. Sin ella no hay cambio | 27/12/2026 | 8.6 |
| Licencia del repositorio | Todos los derechos reservados: el código se puede leer, pero no reutilizar | 27/12/2026 | 1.2 |
| Uso de football-data.org | Se usa también en la app publicada y en el MCP: han contestado que la API es pública y de uso libre. La atribución de 6.4 se mantiene | 27/12/2026 | 3.3, 5.10, 6.4 |
| Direcciones de los bares | Se buscan aparte, sin que el dueño espere, con un máximo de cinco cambios al día. Más adelante, el dueño elige su sitio en el mapa | 28/12/2026 | 1.3, 5.11 |

### Pendientes

| Decisión | Recomendación | Puntos afectados |
|---|---|---|
| Alojamiento | VPS (API + Caddy) y MongoDB Atlas en un plan de pago | 3.1 |
| Dominio | Uno propio: `api.` para la API y el dominio raíz para las páginas legales | 3.4, 6.2, 6.4, 7.1 |
| Seguimiento de errores | Sentry para backend y app, en la región de la UE | 3.8 |
| Proveedor de email | Un SMTP transaccional con servidores en la UE | 6.1 |
| Primeros bares | Empezar por una sola ciudad | 7.6 |
| Cuenta de Play | Personal u organización: cambia el requisito de la prueba cerrada y los datos que se publican | 6.4, 7.7 |

## Forma de trabajo

- Un PR por punto, en una rama con su número (p. ej. `fase-5/5.3-refresh-tokens`), con la CI en verde y tests del cambio.
- La casilla de este documento se marca en el mismo PR: el plan refleja siempre el estado real.
- Nunca se mezclan reformateo y lógica en un mismo PR.
- Desde que exista staging (3.10), un punto se cierra cuando funciona allí.
- Con tres personas, el trabajo se reparte bien por áreas: backend (1.3–1.7, 2.2–2.4 y fase 4), Android (1.8–1.11, 2.5, 2.6 y la parte móvil de las fases 5 y 6) e infraestructura (1.2, fase 3, 7.1 y 7.2). Las fases 2 y 3 pueden avanzar a la vez.
