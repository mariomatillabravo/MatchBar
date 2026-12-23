# Diseño de MatchBar

Documento vivo, creado el 23/12/2026. Recoge qué aspecto se busca para la app y
cómo se va a elegir. Es la base del punto 6.6 del [plan](PLAN-PRODUCCION.md) y
del aspecto del mapa (5.5).

**Estado:** sin elegir. Falta hacer las tres propuestas. La app no se toca hasta
que haya una elegida.

## Lo que no cambia

- **El verde es el color de la marca.** El resto de la paleta puede variar.
- El logo se queda como está; se podrá retocar más adelante.
- Los equipos se muestran por su nombre, sin escudos (4.4).
- La app se puede usar en claro y en oscuro.
- El mapa general va a pantalla completa, sin la cabecera «Mapa de bares», y con un estilo limpio, parecido al de Google Maps o Apple Maps.

## Qué hay que mejorar

La app funciona, pero parece una plantilla. Lo que más se nota:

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

Cada una parte de una guía distinta, para que sean diferentes de verdad.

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

## Cómo se elige

Se puede escoger una entera o mezclar partes. La elegida tiene que cumplir:

- Funciona en claro y en oscuro, y con letra grande.
- Contraste de 4,5:1 en los textos y zonas táctiles de 48 dp.
- Se puede hacer en Jetpack Compose sin librerías nuevas de interfaz.
- Las fuentes tienen licencia libre y se incluyen en la app.
- Las animaciones respetan el ajuste del sistema que las reduce.

## Después de elegir

1. Completar este documento con el diseño elegido: colores, tipografía, formas, espacios, movimiento y tono de los textos.
2. Pasar la fila «Diseño visual» del plan a decisiones tomadas.
3. Aplicarlo en `ui/theme` y en los componentes comunes, y después pantalla a pantalla (6.6). Las pantallas que se rehacen en la fase 5 nacen ya con él.
