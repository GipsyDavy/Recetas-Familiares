# Relevo operativo

**Tarea activa:** `fix-2026-12-22-subida-y-sesion`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-22

## Retomar aquí

Rama local `fix/compra-defectos-uso`, en el worktree `recetas-lista-compra`, desde `main` (`7fdcc5a`). Empezar por
[AGENTS.md §1](AGENTS.md).

- **De dónde viene:** la compra manual (PR #42) está en `main` y desplegada desde el 2026-12-22, con las migraciones V21 y V22.
  La prueba manual en emulador y escritorio no perdió datos, pero encontró seis defectos de uso. El usuario ordenó corregirlos
  antes de publicar la 1.5.0.
- **Cinco son de interfaz (nivel M)** y ya tienen commit: aviso «Deshacer» tapado por el teclado, cantidad no válida sin
  explicar, «atrás» que cerraba la aplicación, productos comprados ilegibles con tema oscuro y error técnico en inglés.
- **El sexto es esta tarea H:** lo guardado sin red (compra, recetas, despensa, favoritos y notas) esperaba al trabajo periódico
  de 30 minutos, y tras un 409 lo que no chocaba no se volvía a subir hasta la siguiente sincronización.
- **Diseño:** tras resolver un 409 se repite la subida una sola vez, si siguen la misma familia y sesión. Si queda algo pendiente
  se programa un trabajo único que Android lanza al haber red. Sin cambios en el servidor ni en el esquema de Room.
- **Rondas 1 y 2:** [Codex](docs/operations/validation/fix-2026-12-22-subida-al-reconectar/codex.md) y [Antigravity](docs/operations/validation/fix-2026-12-22-subida-al-reconectar/antigravity.md) pidieron cambios sobre `696ec8b` y `9a4be4f`. Los de la ronda 1 se
  corrigieron en `9a4be4f`; H1 de Antigravity se descartó.
- **Corregido tras la ronda 2** en `70a3853`, con cada fallo reproducido antes por una prueba en rojo:
  - **R8 y H7:** se observan las filas pendientes con su fecha, no solo si hay alguna: cada edición programa su subida aunque los
    reintentos anteriores se agotaran. Lo que la sincronización retira o repite no programa nada.
  - **R9:** desde que se envía el lote hasta guardar la respuesta no se cancela.
  - **R11 y H6:** el trabajo periódico hace un intento por ciclo y solo reintenta una descarga a medias. Los rechazos permanentes
    no se repiten; el 400, una vez.
  - **R12 y R13:** las respuestas simuladas confirman lo que se envió, se comprueban valor y versión finales, y `SyncWorkerTest`
    ejecuta el `doWork()` real.
- **No corregido, en la [hoja de ruta](docs/roadmap.md):** R6 (respuesta perdida por la red o por la muerte del proceso y nueva edición de lo mismo)
  en el sprint 2.2, y R10 (la petición toma la sesión vigente; anterior a la tarea) en el 6.2.
- **Validado:** suite de Android sobre `70a3853`, 263 pruebas y 0 fallos; escaneo sin bloqueantes. En emulador, contra la
  base de pruebas: tras un rechazo, lo guardado después sin red hizo subir todo 7 s después de volver la red, con la aplicación
  en segundo plano. El corte de una subida ya enviada solo está cubierto por la prueba automática: en el emulador no se logró provocar.
- **Ronda 3, la última:** Codex pide cambios y Antigravity aprueba con reservas Bajas (H8 a H10). R8 y R9 quedan cerrados.
  - **Bloqueante R14:** si se cierra la sesión con una subida en vuelo y la misma persona vuelve a entrar antes de que llegue la
    respuesta, `reconcileAcks` no encuentra la fila, que quitó el vaciado de Room, la toma por borrada y deja pendiente su
    borrado en el servidor. Contrastado leyendo el código, sin reproducir. Ya podía ocurrir con «Actualizar» y con el trabajo
    periódico; `NonCancellable` lo extiende a la subida inmediata. Antigravity no lo vio: da por suficiente comparar la persona.
  - **R15 (Media):** un fallo de red seguido del primer 400 deja lo válido para el trabajo periódico. **R16 (Baja):** ninguna prueba
    agota de verdad los reintentos.
- **Decisión del usuario (2026-12-22): corregir.** `fix-2026-12-22-subida-al-reconectar` queda SUSTITUIDA y la sucesora `fix-2026-12-22-subida-y-sesion` corrige R14, R15,
  R16 y las reservas H9 y H10. R10 (y H8) siguen en el sprint 6.2, y R6 en el 2.2.
- **Siguiente paso:** reproducir R14, corregir, validar y, con autorización del usuario, enviar la ronda 1 a Codex y a Antigravity.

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
