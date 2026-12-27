# Diseño de MatchBar

Documento vivo, creado el 23/12/2026. Recoge el diseño elegido para la app y cómo
se llegó a él. Es la base del punto 6.6 del [plan](PLAN-PRODUCCION.md) y del
aspecto del mapa (5.5).

**Estado:** elegido el 26/12/2026. Es la propuesta C, afinada en varias rondas
sobre una maqueta. La app todavía no lo aplica: se hace en el punto 6.6 y en las
pantallas que se rehacen en la fase 5.

## Lo que no cambia

- **El verde es el color de la marca.** El resto de la paleta puede variar.
- El logo se queda como está; se podrá retocar más adelante.
- Los equipos se muestran por su nombre, sin escudos (4.4).
- La app se puede usar en claro y en oscuro.
- El mapa general va a pantalla completa, sin la cabecera «Mapa de bares», y con un estilo limpio, parecido al de Google Maps o Apple Maps.

## El diseño elegido

Las medidas están en dp y los tamaños de letra, en sp. Salen de la maqueta: al
pasarlas a Compose se comprueban en un móvil.

### Colores

| Uso | Claro | Oscuro |
|---|---|---|
| Fondo | `#EEF1EA` | `#10221A` |
| Tarjetas, hojas y menú | `#FFFFFF` | `#1B3227` |
| Zonas suaves dentro de una tarjeta | `#EEF1EA` | `#274234` |
| Texto principal | `#0C2217` | `#EFFAF2` |
| Texto secundario | `#53625A` | `#A8BDB0` |
| Líneas | `#E3E8DF` | `#2C4738` |
| **Verde de marca** | `#1FD36E` | `#1FC468` |
| Texto sobre el verde | `#05281A` | `#05281A` |
| Borde del icono activo del menú | `#0C2217` | `#083A22` |

- El verde se reserva para lo más importante de cada pantalla: el partido destacado, «Llegar» y el botón principal.
- Amarillo `#FFD95A` para la nota de un bar, con texto `#3A2C00`; estrellas de las reseñas en `#F2A900`.
- Corazón de guardado en `#FF6B4A`. Los corazones del balón, en el mapa, en rojo `#E0213A`.
- Iconos de Cuenta sobre azul `#8FCDFF`, amarillo `#FFD95A`, malva `#C9B8FF` y coral `#FF9B7B`.

Colores del mapa:

| Uso | Claro | Oscuro |
|---|---|---|
| Suelo | `#E9EEE4` | `#132A20` |
| Calles, de menor a mayor | `#F7F9F4`, `#FFFFFF`, `#FFFFFF`, `#FFEEB0`, `#FFDD76` | `#1B382B`, `#224335`, `#2B5141`, `#4D5A35`, `#6A6A33` |
| Borde de las calles | `#CDD7C6` | `#0F2219` |
| Parques | `#9FE2AE` | `#1B5236` |
| Agua | `#8FD0F7` | `#1B4C68` |
| Nombres de barrios | `#4B5A51` | `#A8BDB0` |

### Tipografía

- **Gabarito** (800) para títulos, horas, números y botones principales. **Figtree** (400–800) para lo demás. Las dos tienen licencia libre (SIL OFL) y se incluyen en la app.
- Tamaños: texto 16; secundario 14; título de pantalla 42; título de la hoja de un bar 30; título de sección 22; hora de un partido 21; hora del partido destacado 96, y 70 en la hoja del mapa.
- Nada de etiquetas en mayúsculas.

### Formas y espacios

- Margen lateral de 16. Zonas táctiles de 48 como mínimo.
- Redondeo según la importancia: hojas 32, partido destacado 28, tarjetas 26, botón principal y campos 20. Filtros, menú y botones redondos, en píldora o círculo.
- Colores planos, sin degradados. Sombra solo en lo que flota sobre otra cosa: menú, filtros y hojas.

### Menú inferior

Barra flotante en píldora con cuatro pestañas: Mapa, Partidos (un balón),
Favoritos y Cuenta. La activa va dentro de otra píldora, con el icono relleno de
verde. En la maqueta mide 361 × 70.

| Pantalla | Qué hace el menú |
|---|---|
| Mapa | Al arrastrar el mapa o hacer zoom, encoge hacia el centro (299 × 56) y pierde los nombres; los iconos encogen menos, al 94 %. Solo recupera su tamaño al cambiar de pantalla |
| Partidos | Al bajar por la lista sale de la pantalla y al subir vuelve. Muy sensible: bastan unos 4 dp |
| Favoritos y Cuenta | Fijo |

### Pantallas

**Mapa**

- A pantalla completa. Arriba a la derecha, el filtro de competición y, en el borde, la lupa del buscador.
- Se centra en la ubicación del usuario cada vez que se abre la app y cada vez que se vuelve al mapa desde otra pantalla. No hay botón de centrar en ningún sitio.
- Excepción: al volver de la ficha de un bar abierta desde el mapa, sigue en ese bar con su hoja abierta.
- Cada bar es una caña con un balón encima, de 38 × 46. Si está en Favoritos, el balón lleva corazones rojos en lugar de parches, y cambia en cuanto se guarda o se quita.
- Los nombres de los bares no se ven con el zoom normal: solo al tocar un bar o al acercar mucho el mapa.

**Hoja de un bar, sobre el mapa**

- Nombre (abre la ficha), dirección, distancia y nota.
- Un solo partido, en verde: el más próximo y, a la misma hora, el de los equipos más importantes. Al tocarlo se abre la ficha.
- Botones: Llegar (el más destacado), Llamar, Guardar y Ver bar.

**Partidos**

- Uno destacado arriba, en verde, con la hora muy grande. Los demás, agrupados por día.
- Los equipos, siempre enfrentados en la misma línea con «VS» en medio, también en la ficha del bar.
- Cada competición lleva la bandera de su país o región y el número de bares que ponen el partido.

**Ficha de un bar**

- Foto; nombre con la flecha de llegar al lado, sin texto; dirección; descripción; Llamar y Carta; notas, con la total en amarillo; y pestañas Partidos y Reseñas.
- Cada reseña, con su nota y una estrella.

**Favoritos:** lista de bares guardados en una tarjeta.

**Cuenta:** nombre grande, accesos en cuadrícula de 2 × 2 y ajustes en una lista, con icono de color y una línea que explica cada uno.

**Entrar:** cabecera verde con el nombre y el balón; el formulario, en una hoja que sube sobre ella.

### Movimiento

| Qué | Duración | Curva |
|---|---|---|
| El menú encoge en el mapa | 400 ms | `cubic-bezier(.2, 0, 0, 1)` |
| El menú vuelve en Partidos | 280 ms | `cubic-bezier(.2, .8, .2, 1)` |
| El menú se esconde en Partidos | 300 ms | `cubic-bezier(.35, 0, .6, 1)` |
| Cambio de pestaña en el menú | 360 ms | `cubic-bezier(.3, 1.35, .5, 1)` |

El menú se esconde y vuelve al mismo ritmo: se ve moverse unos 200 ms en los dos
casos. Las curvas son distintas a propósito; con la misma, parecía desaparecer de
golpe.

Si el sistema tiene reducidas las animaciones, los cambios son inmediatos.

### Textos

Frases cortas, de tú y con verbos claros: «Guardar», «Llegar», «Ver bar». Un botón
dice lo que hace, y el aviso que sale después usa la misma palabra: «Guardado en
Favoritos».

### Lo que falta para poder aplicarlo

El diseño usa datos que la API aún no da: el punto 5.9 del plan los reúne.

## Qué se quería mejorar

La app funciona, pero parece una plantilla. Lo que más se notaba:

- Fondo casi negro con un único verde vivo.
- Todas las tarjetas iguales: mismo redondeo, mismo tamaño y mismo peso, sea cual sea su importancia.
- Degradados de verde a azul como adorno, en botones y avatares.
- Etiquetas en mayúsculas encima de los contenidos.
- Tipografía del sistema, sin personalidad propia.

## Referencias

Se toman ideas, nunca recursos: ni iconos, ni ilustraciones, ni tipografías de
marca, ni textos.

| App | Qué interesa |
|---|---|
| **PayPal** | Una sola tarjeta de color plano como protagonista, con el dato principal muy grande; el resto, en neutros. Pestañas en píldora. Barra inferior flotante, con la pestaña activa dentro de otra píldora. Tipografía con carácter. Filas con el icono en un círculo |
| **Uber y Uber Eats** | El contenido, en una hoja redondeada que sube sobre una cabecera de color. Filtros en píldora con flecha que abren un desplegable desde abajo. Categorías con ilustración. El buscador abajo, al alcance del pulgar. Tarjetas de local con foto, nota y un dato útil. En la cuenta: nombre grande, accesos en cuadrícula de 2×2 y, debajo, una lista con icono y descripción |
| **Telegram** | Ajustes en una lista con iconos de colores y una línea que explica cada opción. Barra flotante con cuatro pestañas. Animaciones cortas que siguen al dedo y menús que nacen del punto que se toca |
| **Winamax** | Los partidos: marcador o rivales muy grandes, tarjetas destacadas distintas de las normales y datos en celdas fáciles de tocar. Solo su forma de presentar los datos: nada de cuotas ni aspecto de apuestas |

Lo que se repite en casi todas: barra inferior flotante, un elemento protagonista
por pantalla y color reservado para lo importante.

## Las tres propuestas

Se compararon el 23/12/2026 y se eligió la C. Cada una partía de una guía distinta, para que sean diferentes de verdad.

| Propuesta | Ambiente | Skill de partida |
|---|---|---|
| **A. Estadio de noche** | Oscura y con carácter: focos, césped, marcador | `frontend-design` |
| **B. Limpia y sobria** | Clara, con mucho aire y pocos elementos, al estilo de Apple pero con los componentes y gestos de Android | `apple-design` |
| **C. Mezcla de referencias** | Menús de Telegram, estructura de Uber y tarjetas con identidad como las de PayPal; partidos al estilo de Winamax | `ui-ux-pro-max` |

**Pantallas**, las mismas en las tres:

1. Entrar.
2. Mapa, con la hoja de un bar abierta.
3. Partidos, con sus filtros.
4. Ficha de un bar.
5. Cuenta, con sus opciones.

**Datos**, también los mismos: los bares de prueba de `DataSeeder` («Bar
Centenario» y «El Rincón del Hincha»), la usuaria de prueba Lucía Gómez y
partidos de liga con nombres largos y cortos, para ver cómo se parten.

**Formato:** maquetas HTML a tamaño de móvil, fuera del código de la app y
comparables una al lado de otra. Con movimiento donde importa: abrir la hoja del
bar, desplegar un filtro y cambiar de pestaña.

## Qué tiene que cumplir

Vale también para la app, no solo para la maqueta:

- Funciona en claro y en oscuro, y con letra grande.
- Contraste de 4,5:1 en los textos y zonas táctiles de 48 dp.
- Se puede hacer en Jetpack Compose sin librerías nuevas de interfaz.
- Las fuentes tienen licencia libre y se incluyen en la app.
- Las animaciones respetan el ajuste del sistema que las reduce.

## Cómo se aplica

Primero en `ui/theme` y en los componentes comunes, y después pantalla a pantalla
(6.6). Las pantallas que se rehacen en la fase 5 nacen ya con este diseño.
