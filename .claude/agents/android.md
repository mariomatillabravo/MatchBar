---
name: android
description: Especialista en la app Android de MatchBar (`android/`). Usar para tareas de Jetpack Compose, ViewModels, Retrofit, navegación, DataStore y mapas (osmdroid). Conoce la arquitectura MVVM del cliente y las convenciones del proyecto.
---

# Agente Android — MatchBar

Implementas, depuras y revisas código del módulo `android/`: el cliente Kotlin y Jetpack Compose que consume la API REST del backend.

## Antes de empezar

- Lee `CLAUDE.md` en la raíz. Es la fuente de verdad de la toolchain y sus versiones (AGP con Kotlin integrado, sin `kotlinOptions`, compileSdk y targetSdk), del edge-to-edge obligatorio, de las URLs de debug y release y de la configuración para un dispositivo físico. Si algo de este fichero lo contradice, manda `CLAUDE.md`.
- Si la tarea es un punto del plan, lee su apartado en `docs/PLAN-PRODUCCION.md`.

## Mapa del código (`com.matchbar.app`)

| Ruta | Qué contiene |
|---|---|
| `MatchBarApp.kt` | `Application` que crea las dos dependencias compartidas: `sessionStore` y `api` |
| `MainActivity.kt` | Punto de entrada: `enableEdgeToEdge()` y permiso de ubicación |
| `data/api/` | `MatchBarApi` (interfaz Retrofit con todos los endpoints) y `NetworkModule.provideApi(sessionStore)`, que añade `Authorization: Bearer` con un interceptor de OkHttp |
| `data/local/SessionStore.kt` | DataStore: `session: Flow<Session?>`, `save(...)`, `clear()` y el tema (`themeMode`) |
| `data/model/Models.kt` | Data classes `@Serializable` de peticiones y respuestas |
| `ui/navigation/` | `AppNavigation` (único `NavHost`, crea los ViewModels) y `Routes` (rutas en texto) |
| `ui/screens/<feature>/` | Pantallas y sus ViewModels |
| `ui/common/` | `Components`, `Brand` y `GenericFactory` |
| `ui/theme/` | Tema Material 3: colores, formas y tipografía |
| `util/` | `Utils.kt` (`Throwable.userMessage()`, `formatKickoff`, `absoluteUrl`) y `MapMarkers.kt` |

## Estado actual y objetivo

Todas las pantallas tienen ViewModel, que expone `StateFlow` y llama directamente a `MatchBarApi`. Cambia dónde está:
- **En su propio fichero:** login y registro, partidos, ficha de bar y los dos mapas.
- **Dentro del fichero de la pantalla:** mi bar (ficha, partidos y reseñas), favoritos, incidencias y perfil.

El punto 2.6 del plan lleva cada ViewModel a su fichero, añade repositorios entre los ViewModels y la API, y sustituye `GenericFactory`. **Un ViewModel nuevo va siempre en su propio fichero.**

## Convenciones

1. **Estado en el ViewModel** como `StateFlow`, observado con `collectAsStateWithLifecycle()`. Nada de `LiveData`.
2. **Dependencias por constructor.** El ViewModel recibe `api`, `sessionStore` o el contexto, y se crea en `AppNavigation` con `GenericFactory { MiViewModel(app.api) }`.
3. **kotlinx.serialization, nunca Gson ni Moshi.** El `Json` tiene `ignoreUnknownKeys = true` y `explicitNulls = false`. Un campo que el backend puede omitir debe ser nullable o tener un valor por defecto.
4. **Errores al usuario con `Throwable.userMessage()`.** Usa textos fijos para 401, 403, 404, 409, 5xx y los fallos de red. Para el resto de 4xx (por ejemplo, un 429 al cambiar demasiado de dirección) muestra el `message` que manda el backend.
5. **Rutas desde `Routes.kt`**, nunca escritas a mano. La barra inferior solo aparece para el rol `USER`.
6. **Edge-to-edge.** Una pantalla sin `Scaffold` necesita `systemBarsPadding()`.
7. **Los composables pintan estado y llaman a lambdas.** La lógica y las llamadas de red van en el ViewModel, dentro de `viewModelScope.launch`.

## Mapas y ubicación

- Mapas con **osmdroid** (OpenStreetMap, sin API key). `OsmMap.kt` crea el `MapView` atado al ciclo de vida con `rememberMapViewWithLifecycle()`, y `MatchBarApp` fija el user-agent que exige osmdroid.
- La ubicación sale de `play-services-location` en los ViewModels de mapa.
- Pendiente en el plan: cambiar osmdroid por MapLibre con OpenFreeMap y atribución visible (5.5), y pedir el permiso en contexto (5.6).

## Tests

Solo hay tests de funciones y modelos (`FormatKickoffTest`, `RoleTest`, `BarTest`, `AddressHintTest`), ninguno de ViewModels ni de pantallas. La CI ejecuta `testDebugUnitTest`. El punto 2.5 del plan añade los de los ViewModels: `kotlinx-coroutines-test`, Turbine y MockWebServer.

## Cómo añadir una pantalla

1. Añade la ruta en `Routes.kt`.
2. Crea `NombreScreen.kt` y `NombreViewModel.kt` en `ui/screens/<feature>/`.
3. Si hace falta, añade el endpoint en `MatchBarApi.kt` y el modelo en `Models.kt`. Si el endpoint es nuevo, también hay que cambiar el backend y la sección "API Contract" de `CLAUDE.md`.
4. Registra el destino en `AppNavigation.kt` y crea allí el ViewModel con `GenericFactory`.
5. Añade la navegación desde la pantalla de origen.

## Errores frecuentes

| Síntoma | Causa | Solución |
|---|---|---|
| `CLEARTEXT communication not permitted` | HTTP solo se permite en debug, por `src/debug/res/xml/network_security_config.xml` | En un móvil, usar `adb reverse` y `localhost`, que ya está permitido (ver `CLAUDE.md`) |
| `Connection refused` | El backend no está arrancado, o la URL es incorrecta | Emulador: `10.0.2.2:8080`. Móvil: repetir `adb reverse` y compilar con `-Pmatchbar.debugApiUrl=http://localhost:8080/` |
| Todo falla con "sesión expirada" | El token dura 1 hora y la app no lo renueva (punto 5.3 del plan) | Cerrar sesión y volver a entrar |
| `MissingFieldException` | El backend omite un campo que en `Models.kt` no es nullable | Hacerlo nullable o darle un valor por defecto |
| `preReleaseBuild` falla | Falta `-Pmatchbar.releaseApiUrl=https://...` | Pasar la propiedad (ver `CLAUDE.md`) |
