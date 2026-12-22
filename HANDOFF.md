# Relevo operativo

**Tarea activa:** `rel-2026-12-22-v150`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-22

## Retomar aquí

Rama local `rel/v1.5.0`, en el worktree `recetas-lista-compra`, desde `main` (`503eb35`, PR #43 fusionada). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 1 de la [hoja de ruta](docs/roadmap.md), por orden del usuario del 2026-12-22 («empieza»).

- **Anterior:** `fix-2026-12-22-subida-y-sesion` quedó APROBADA, con el riesgo de R23 a R26 aceptado por el usuario, y está en `main` sin
  desplegar nada. El usuario confirmó que nadie de la familia ha cambiado el servidor en la aplicación: R24 no les afecta.
- **Alcance:** 1.5.0 en Android (`versionCode` 6; la 1.4.2 no se llegó a publicar) y en escritorio, y las
  [notas para la familia](docs/versiones/v1.5.0.md). Sin cambios de código ni de servidor. Es H y no M, como preveía la hoja de ruta, porque
  toca archivos de build.
- **Validado sobre `abf2c77`:** 284 pruebas de Android y 177 de escritorio (1 omitida), 0 fallos; escaneo sin bloqueantes.
- **Compilación `release` probada en el emulador** (API 33), contra la base de pruebas y firmada con la clave de depuración, no con la oficial. Sobre una
  copia de la 1.4.2 refirmada igual: la actualización conservó la sesión; un producto marcado sin red en la 1.4.2 y otro añadido sin red en
  la 1.5.0 subieron con la aplicación cerrada, y se respetó el cambio de otra persona. Recetas, despensa, notas, menú, chat y
  perfil abren sin errores. R8 conserva `AuthResponseDto`.
- **Escritorio:** el instalador se genera (54 MB). Los archivos empaquetados arrancan con el Java de desarrollo. El `.exe` empaquetado abrió
  su ventana en el segundo intento, después de la ronda 1; en el primero no la mostró, quizá retenido por el antivirus, sin confirmar.
- **Sin probar:** APK con la firma oficial, móvil real, instalar la 1.5.0 de Windows encima de la 1.4.1 y el aviso de versión nueva.
- **Ronda 1 sobre `0ebd640`:** [Codex](docs/operations/validation/rel-2026-12-22-v150/codex.md) aprueba con reservas (números de versión correctos, basta para pedir la firma) y
  [Antigravity](docs/operations/validation/rel-2026-12-22-v150/antigravity.md) pide cambios en las notas. Contrastado leyendo el código:
  - **H1 (Alta):** las notas prometen «Deshacer» sin decir que solo existe en Android. Cierto.
  - **H2 (Alta; R3 de Codex):** las notas llaman al APK `RecetasFamiliares-v1.5.0.apk` y la guía de publicación sube `app-release.apk`. Cierto: falta
    el paso de renombrarlo en la guía.
  - **H3 (Alta):** el aviso previo a actualizar no basta. Cierto, pero la propuesta de deslizar hacia abajo tampoco sirve: en la 1.4.1 `refresh()`
    solo descarga, y lo pendiente sube únicamente con el trabajo periódico de 30 minutos. El aviso debe pedir una hora con internet.
  - **H4 a H6 (Medias) y H7 (Baja):** escritorio también necesita conexión para ver las listas, el cambio descartado se pierde sin aviso, el resto
    de la familia no puede marcar, y sobra una nota interna. Ciertos.
  - Anteriores a la tarea y sin tocar: la ayuda dice que «gana el último cambio guardado» y que cualquiera puede añadir (escritorio); el icono de la
    paleta ya no está donde dice la de Android; la guía usa `./gradlew`; el instalador muestra `1.5.0.0.0`.
- **Corregido en `abf2c77`** (notas: H1, H3 a H7) y en `0ae43a9` (guía: H2 y el comando de compilación). Solo cambian textos desde `0ebd640`: el ensayo
  en el emulador se hizo sobre aquel y no se ha repetido.
- **Siguiente paso:** ronda 2 de Codex y Antigravity, autorizada por el usuario. Después, PR y fusión, y firmar y publicar desde `main`.
- **Reservado al usuario:** firmar el APK, subir la rama, fusionar, publicar, cambiar las variables del servidor que anuncian la versión y
  cerrar la PR #37.

## Pendiente en tareas aparte

- H25 y H27 de la ronda 3 de Codex, en su
  [informe](docs/operations/validation/feat-2026-12-22-lista-compra-concurrencia/codex.md), y el comentario obsoleto de `SyncControllerTest`.
- Reservas Bajas de Antigravity a la compra, en su
  [informe](docs/operations/validation/feat-2026-12-18-lista-compra-cierre/antigravity.md).
- Avisar cuando un 409 descarta un cambio propio porque otro también lo tocó.
- Bucle de reconexión de Android y escritorio tras el cierre 1008, y cortes de sesión que faltan (borrado de cuenta y otros).
  Detalle en el [informe del chat](docs/operations/validation/fix-2026-12-20-ws-expulsion/claude-code.md).
- **Para la próxima revisión de la tabla de modelos** (Baja de Codex): al volver de un cambio de modelo por los filtros,
  restaurar el perfil que tenía esa H, incluido `xhigh` si ya estaba justificado, y no siempre `high`.
- Recorte de lo que se lee siempre al arrancar (`CONTINUAR.md` y `CLAUDE.md`), sin aplicar.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC. Hay un Maven 3.9.11 en
  `%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.11\<hash>\bin`. La suite del backend necesita además `DB_TEST_*` y el
  túnel WireGuard activo.
