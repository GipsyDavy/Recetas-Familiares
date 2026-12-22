# Relevo operativo

**Tarea activa:** `fix-2026-12-22-subida-al-reconectar`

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
- **Ronda 1:** [Codex](docs/operations/validation/fix-2026-12-22-subida-al-reconectar/codex.md) y [Antigravity](docs/operations/validation/fix-2026-12-22-subida-al-reconectar/antigravity.md) pidieron cambios sobre `696ec8b`.
- **Corregido** en `9a4be4f`, con cada fallo reproducido antes por una prueba en rojo:
  - **R1:** la familia y la persona se capturan una vez y valen para los dos intentos; si la persona cambia mientras se prepara el
    lote, no se envía.
  - **R2, H2 y H4:** lo nuevo sustituye a la subida que espera y solo se pone detrás de la que está en marcha. Girar la pantalla no la
    reinicia. Sin familia activa se cancela.
  - **R3:** pasar de una familia con pendientes a otra también programa su subida.
  - **R4 y H3:** 5 reintentos como máximo, también en el trabajo periódico, que compartía la espera creciente de hasta 5 horas.
  - **R5:** un corte al traer cambios ya no oculta el 400 o el 403 original.
  - **R7:** cola probada con WorkManager real en Robolectric; ACK, valores y cursor comprobados tras un 409.
  - **R6 y H5:** límites sin pérdida de datos, escritos en `CONTINUAR.md`.
  - **H1 de Antigravity, descartado:** el servidor sí responde con el identificador enviado (`discardedFavorite` en `SyncService`) y
    `FavoriteSyncSequencesTest` exige que no quede ningún favorito pendiente. Al encargo le faltaba ese archivo.
- **Validado:** suite de Android sobre `9a4be4f`, 255 pruebas y 0 fallos; escaneo sin bloqueantes. En emulador, contra la base de
  pruebas: con 87 s de espera vieja, lo añadido sin red subió con la aplicación cerrada 13 s después de volver la red, y cerrar la
  sesión canceló la subida programada.
- **Límite conocido:** si ya quedaba algo pendiente, lo nuevo sube con el siguiente reintento de esa tanda, a 8 minutos como mucho.
- **Siguiente paso:** ronda 2 de Codex y Antigravity, con autorización del usuario. Incluir `SyncService.java` en los dos encargos.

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
