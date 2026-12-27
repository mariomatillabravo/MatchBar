---
name: plan-item
description: Implementa un punto de docs/PLAN-PRODUCCION.md en su propia rama, con tests y su casilla marcada, siguiendo la "Forma de trabajo" del plan. Se invoca con el número del punto, por ejemplo /plan-item 1.1
argument-hint: "[N.M]"
disable-model-invocation: true
---

# Punto $ARGUMENTS del plan de producción

Implementas el punto **$ARGUMENTS** de `docs/PLAN-PRODUCCION.md`: un punto, una rama, un PR. Sigue los pasos en orden. Si un paso dice que pares, explica por qué y espera la respuesta del usuario.

## 1. Comprobaciones previas

- `$ARGUMENTS` debe tener la forma `N.M`, por ejemplo `1.1`. Si no la tiene, para y pide el número.
- `git status --porcelain` debe salir vacío. Si hay cambios, para: no los guardes, no los descartes y no los muevas a otra rama por tu cuenta.
- Ejecuta `git fetch origin` y lee el plan con `git show origin/main:docs/PLAN-PRODUCCION.md`. Si no existe, para: el plan entra en `main` con el PR del punto 0.2, y hay que fusionarlo antes.

## 2. Leer el punto

- Busca la línea `- [ ] **$ARGUMENTS ` y lee el punto entero, con sus subapartados, hasta el siguiente punto o encabezado. Lee también las secciones "Cómo leer este plan", "Decisiones pendientes" y "Forma de trabajo".
- Para en estos casos:
  - El punto ya está marcado (`- [x]`).
  - El punto no existe. Di cuáles quedan pendientes en esa fase.
  - Es una decisión, o depende de una de "Decisiones pendientes" que aún no se ha tomado. Plantea las opciones con tu recomendación; ahí no hay código que escribir.
  - Nombra otro punto que sigue sin marcar (por ejemplo, el 2.6 necesita los tests del 2.5). Pregunta si se sigue de todos modos.
- Si una fase anterior tiene puntos sin marcar, menciónalo, pero no bloquea: el plan permite avanzar las fases 2 y 3 a la vez.

## 3. Crear la rama

- Nombre: `fase-N/$ARGUMENTS-<slug>`. El slug son 2 o 3 palabras del título, en minúsculas, sin tildes y unidas con guiones, como `fase-0/0.3-zona-horaria`.
- Si la rama ya existe en local o en `origin`, para: puede haber trabajo empezado.
- Crea la rama con `git switch --no-track -c <rama> origin/main`. Con `--no-track` no queda siguiendo a `main`.

## 4. Plan corto y OK del usuario

Antes de tocar código:
- Lee `CLAUDE.md`, las convenciones de `.claude/agents/backend.md` o `.claude/agents/android.md` según el módulo, y el código que cita el punto. El plan cita ficheros, clases y métodos: comprueba que siguen siendo correctos, porque el código ha podido cambiar desde que se escribió el plan.
- Presenta en pocas líneas:
  - qué cambia y por qué, con los ficheros que vas a tocar;
  - qué tests añades y qué comprueba cada uno;
  - qué queda fuera, aunque esté relacionado;
  - si el punto es M o L, en qué commits lo divides.
- Espera el OK. Si el punto se queda corto, o el código no coincide con lo que describe el plan, dilo en este momento y no después.

## 5. Implementar

- Haz lo que pide el punto y nada más. Lo que encuentres fuera de su alcance se apunta en el resumen final; no se arregla aquí.
- No mezcles reformateo y lógica: no cambies el estilo ni el orden de los imports del código que no tocas.
- Si el punto toca los dos módulos, delega cada parte en su subagente (`backend` o `android`) con lo acordado en el paso 4. Si toca uno solo, trabaja tú siguiendo sus convenciones.
- Consulta con context7 la API, las opciones o las versiones de una librería antes de usarlas.
- Para ver datos o índices reales, usa el MCP `mongodb`, que es de solo lectura contra la base `matchbar` local. Si no responde, Docker está parado: sigue sin él.
- Siguen valiendo las reglas de secretos de `CLAUDE.md`: no pongas valores por defecto de secretos en `application*.yml`, no añadas nada a `.gitleaksignore` y no leas el `.env`.

## 6. Tests y verificación

- Cada cambio de comportamiento lleva su test. Un punto sin cambios de comportamiento (formato, documentación, dependencias) no necesita tests nuevos, pero dilo.
- Aplica el formato en los módulos que hayas tocado: `./mvnw spotless:apply` o `./gradlew spotlessApply`.
- Ejecuta lo mismo que `.github/workflows/ci.yml` en cada módulo que hayas tocado. Hoy es esto:
  - backend: `./mvnw -B verify` desde `backend/`;
  - Android: `./gradlew --no-daemon spotlessCheck assembleDebug testDebugUnitTest` desde `android/`.

  En PowerShell, los wrappers son `.\mvnw.cmd` y `.\gradlew.bat`.
- Si un test falla, arregla la causa. Nunca desactives, ignores ni relajes un test para que pase.
- Si algo no se puede ejecutar en local (por ejemplo, Android sin el SDK instalado), dilo en el resumen y en el PR. La CI lo comprobará, pero no lo des por probado.

## 7. Plan y documentación

- Marca la casilla del punto (de `- [ ]` a `- [x]`) en el mismo commit que el cambio. No toques las demás.
- Si el cambio deja desfasado algo de `CLAUDE.md` (comandos, convenciones o la sección "API Contract") o de `.claude/agents/`, actualízalo en el mismo PR.
- Si el punto es posterior al 3.10, recuerda en el resumen que no queda cerrado hasta que funcione en staging.

## 8. Revisión y commit

- Revisa `git diff origin/main` entero como lo haría un revisor. Busca código de depuración, comentarios desfasados, ficheros ajenos al punto y secretos.
- Escribe el commit en español, con el formato del repo:
  - Título: `<Área>: <qué cambia> (plan $ARGUMENTS)`. El área es `Backend`, `App`, `CI`, `Docs` o similar. Ejemplo: `Backend: fotos de los bares cacheables (plan 0.4)`.
  - Cuerpo: en párrafos cortos, cuál era el problema y por qué se resuelve así.

## 9. Cierre

- Resume la rama, los commits, los tests que has ejecutado y su resultado, lo que no se ha podido probar y lo que ha quedado fuera.
- Pregunta si hay que hacer push y abrir el PR. Hazlo solo si el usuario responde que sí:
  - `git push -u origin <rama>`;
  - `gh pr create` contra `main`, con el título del commit y un cuerpo que cuente qué cambia, por qué, cómo se ha probado y qué queda pendiente;
  - `gh pr checks --watch`, para seguir la CI.
- Nunca fusiones el PR: lo fusiona el usuario.
