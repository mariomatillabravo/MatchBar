# MatchBar

Aplicación móvil para localizar bares que retransmiten partidos de fútbol en
tiempo real, con backend Spring Boot, app Android nativa (Kotlin + Jetpack
Compose) y panel de administración web.

Proyecto de fin de ciclo DAM — IES Tetuán de las Victorias (curso 2025/2026).

---

## Stack

- **Backend**: Spring Boot 4.1 (Java 21) + Spring Data MongoDB + Spring Security 7 + JWT
- **Base de datos**: MongoDB 7, con índice geoespacial `2dsphere` para buscar
  bares cercanos y GridFS para fotos, cartas y licencias
- **Servicios externos**: football-data.org (calendario de partidos) y Nominatim
  de OpenStreetMap (direcciones → coordenadas)
- **App móvil**: Kotlin + Jetpack Compose + Retrofit + kotlinx.serialization +
  DataStore + Coil, con mapas de OpenStreetMap (osmdroid)
- **Panel admin**: SPA estática (HTML+CSS+JS) servida desde el backend
- **Build**: Maven (backend) + Gradle KTS (Android), ambos con wrapper
- **Despliegue**: Docker Compose (MongoDB + API), con proxy HTTPS opcional (Caddy)
- **CI**: GitHub Actions (formato y tests del backend y de Android, escaneo de secretos con gitleaks)
- **Formato**: Spotless. Antes de cada commit, `./mvnw spotless:apply` en `backend/` y
  `./gradlew spotlessApply` en `android/`

---

## Estructura del repositorio

```
matchbar/
├── backend/                # API Spring Boot
│   ├── src/main/java/com/matchbar/
│   │   ├── config/         # Seguridad, Mongo, clientes externos, datos de prueba y primer admin
│   │   ├── controller/     # Endpoints REST
│   │   ├── dto/            # request/response (records)
│   │   ├── entity/         # Documentos de MongoDB
│   │   ├── exception/      # ApiException + handler global
│   │   ├── repository/     # Spring Data MongoDB
│   │   ├── security/       # JWT, límites de peticiones y de intentos de login
│   │   ├── service/        # Lógica de negocio
│   │   └── util/
│   ├── src/main/resources/
│   │   ├── application.yml # + application-dev.yml
│   │   └── static/admin.html
│   ├── pom.xml
│   └── Dockerfile
├── android/                # App Android
│   ├── app/src/main/java/com/matchbar/app/
│   │   ├── data/           # api / model / local
│   │   ├── ui/
│   │   │   ├── navigation/ # NavHost + rutas
│   │   │   ├── screens/    # auth / matches / map / bars / favorites / profile / settings / incidents / bar
│   │   │   ├── common/     # componentes reutilizables
│   │   │   └── theme/
│   │   └── util/
│   ├── app/build.gradle.kts
│   ├── build.gradle.kts
│   └── settings.gradle.kts
├── deploy/Caddyfile        # Proxy HTTPS opcional
├── docker/mongo-init.js    # Usuario de la API en MongoDB (sin permisos de administrador)
├── docs/                   # Plan de producción
├── .env.example            # Plantilla de configuración y secretos
├── docker-compose.yml
└── README.md
```

---

## Cómo arrancar el backend

La primera vez, crea el fichero de configuración:

```bash
cp .env.example .env
openssl rand -hex 24      # MONGO_ROOT_PASSWORD y MONGO_APP_PASSWORD (uno para cada una)
openssl rand -base64 48   # JWT_SECRET
```

Rellena esas tres variables en `.env` y, para tener datos de prueba en tu máquina, pon
`SPRING_PROFILES_ACTIVE=dev`. Después:

```bash
docker compose up --build   # MongoDB 7 + API en http://localhost:8080
```

`--build` solo hace falta la primera vez y cuando cambia el backend. Para empezar de
cero, `docker compose down -v` **borra la base de datos**.

Los secretos se leen **solo** de variables de entorno (`.env`, fuera de git) y la API
no arranca sin `JWT_SECRET`. Hay dos perfiles:

- `prod` (por defecto): sin datos de prueba. El primer admin se crea con
  `MATCHBAR_ADMIN_EMAIL` / `MATCHBAR_ADMIN_PASSWORD`.
- `dev`: siembra los usuarios de prueba de la tabla siguiente. Solo para tu máquina,
  nunca en un servidor.

Swagger UI (solo perfil `dev`) en `http://localhost:8080/swagger-ui.html` y panel admin en
`http://localhost:8080/admin.html`.

### Con Maven, sin construir la imagen

Solo necesitas el JDK 21: el wrapper descarga y verifica Maven. El perfil `dev` lee el
`.env` de la raíz.

```bash
docker compose up -d mongo
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev   # en PowerShell: .\mvnw.cmd
```

Los tests y la comprobación del formato, `./mvnw verify`, no necesitan MongoDB.

### En un servidor, con HTTPS

Con un dominio que apunte al servidor y los puertos 80 y 443 abiertos, define en `.env`
`MATCHBAR_DOMAIN`, `MATCHBAR_ADMIN_EMAIL` y `MATCHBAR_ADMIN_PASSWORD`, y deja
`SPRING_PROFILES_ACTIVE=prod`. Caddy obtiene y renueva el certificado:

```bash
docker compose --profile tls up -d --build
```

### Usuarios de prueba (solo perfil dev)

Todos tienen contraseña: **`password123`**. Se crean únicamente con
`SPRING_PROFILES_ACTIVE=dev`; en `prod` no existen.

| Email                  | Rol   | Notas                            |
|------------------------|-------|----------------------------------|
| `admin@matchbar.com`   | ADMIN | Acceso al panel web              |
| `mario@test.com`       | USER  | Para probar búsqueda y favoritos |
| `rincon@test.com`      | BAR   | Tiene ficha aprobada             |
| `centenario@test.com`  | BAR   | Tiene ficha aprobada             |
| `penalti@test.com`     | BAR   | Ficha en estado PENDING          |

### Endpoints principales

Salvo los marcados como públicos, todos exigen sesión
(`Authorization: Bearer <token>`); "con sesión" significa cualquier rol.

| Método | Endpoint                          | Acceso     |
|--------|-----------------------------------|------------|
| POST   | `/api/auth/register`              | público    |
| POST   | `/api/auth/login`                 | público    |
| GET    | `/api/bars/images/{fileId}`       | público    |
| GET    | `/api/matches`                    | con sesión |
| GET    | `/api/bars/nearby?lat=&lng=`      | con sesión |
| GET    | `/api/bars/{id}`                  | con sesión |
| GET    | `/api/bars/{id}/reviews`          | con sesión |
| POST   | `/api/incidents`                  | con sesión |
| POST   | `/api/bars/{id}/reviews`          | USER       |
| POST   | `/api/users/me/favorites/{barId}` | USER       |
| GET    | `/api/bars/me`                    | BAR        |
| POST   | `/api/bars/me`                    | BAR        |
| POST   | `/api/bars/me/photos`             | BAR        |
| POST   | `/api/matches/{id}/schedule`      | BAR        |
| GET    | `/api/admin/bars/pending`         | ADMIN      |
| PATCH  | `/api/admin/bars/{id}/approve`    | ADMIN      |

Con el perfil `dev`, Swagger UI documenta todos los endpoints.

---

## Cómo arrancar la app Android

### Requisitos

- Android Studio reciente, con soporte para AGP 9.4 (Gradle 9.8, Kotlin 2.4)
- JDK 17 o superior
- Emulador o móvil con Android 8.0 (API 26) o superior. La app usa
  `targetSdk 36` (Android 16), el mínimo que exige Google Play desde el 31/08/2026.

### Pasos

1. Asegúrate de que el backend esté corriendo en tu máquina (puerto 8080).
2. Abre la carpeta `android/` con Android Studio.
3. **Importante**: en debug la URL de la API es `http://10.0.2.2:8080/`,
   que es la dirección de `localhost` del PC anfitrión vista desde el emulador.
   - Para probar en un móvil, actívale la depuración por USB, conéctalo y ejecuta
     desde `android/` (`adb` está en `platform-tools`, dentro del SDK):
     ```bash
     adb reverse tcp:8080 tcp:8080
     ./gradlew installDebug -Pmatchbar.debugApiUrl=http://localhost:8080/
     ```
     `adb reverse` lleva el puerto 8080 del móvil al del PC, así que el backend no
     se expone a la red local. Hay que repetirlo cada vez que se reconecta el móvil.
4. Pulsa **Run**. Los mapas usan OpenStreetMap (osmdroid) y no necesitan API key.

### Release firmada (para Google Play)

1. Crea la clave de subida **una sola vez** y guárdala fuera del repositorio.
   Con Play App Signing, obligatorio en las apps nuevas, Google guarda la
   clave que firma la app que se instala y tú firmas cada subida con esta. Si la
   pierdes o se filtra, puedes pedir que la restablezcan desde Play Console:
   ```bash
   keytool -genkeypair -v -keystore ~/matchbar-release.jks -alias matchbar \
           -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Añade a `~/.gradle/gradle.properties` (nunca al repo):
   ```properties
   matchbar.releaseApiUrl=https://api.tudominio.com/
   matchbar.keystore.path=/ruta/a/matchbar-release.jks
   matchbar.keystore.password=...
   matchbar.key.alias=matchbar
   matchbar.key.password=...
   ```
   (En CI se pueden usar las variables `MATCHBAR_KEYSTORE_PATH`,
   `MATCHBAR_KEYSTORE_PASSWORD`, `MATCHBAR_KEY_ALIAS` y `MATCHBAR_KEY_PASSWORD`.)
3. `./gradlew bundleRelease` genera el `.aab` firmado en
   `app/build/outputs/bundle/release/`. Sin la clave configurada, el build
   termina igual pero sin firmar (sirve para comprobar, no para publicar).

La release activa R8 (código reducido y ofuscado) y no incluye la sesión en
las copias de seguridad del móvil (`allowBackup="false"`).

### Flujo de uso típico

1. Pantalla de login → usa `mario@test.com` / `password123`.
2. Verás la lista de partidos próximos.
3. Pulsa un partido → se abre el mapa con los bares cercanos que lo emiten.
4. Pulsa un bar → ves la ficha, las valoraciones y puedes marcarlo favorito.
5. Cierra sesión y entra como `rincon@test.com` para ver la pantalla de bar
   con su ficha editable.

Para aprobar bares pendientes se usa el panel web; la app no admite cuentas de
administración.

---

## Panel de administración web

Disponible en `http://localhost:8080/admin.html`.

Inicia sesión con `admin@matchbar.com` / `password123` (perfil `dev`). Desde
ahí se validan los bares pendientes, tras revisar su licencia, se gestionan
bares y usuarios y se atienden las incidencias que envían desde la app.

---

## Hoja de ruta

El camino hasta la publicación en Google Play, con cada mejora pendiente y
su estado, está en [docs/PLAN-PRODUCCION.md](docs/PLAN-PRODUCCION.md).

---

## Equipo

- Roberto Fernández Picatoste
- Roberto Asperilla Rabadán
- Mario Matilla Bravo

---

## Licencia y seguridad

El código se puede consultar, pero no reutilizar sin permiso: todos los derechos
reservados ([LICENSE](LICENSE)). Para avisar de un fallo de seguridad, sigue
[SECURITY.md](SECURITY.md).
