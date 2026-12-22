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
- **Validado:** suite de Android en verde sobre `696ec8b`, escaneo sin bloqueantes y los seis arreglos vistos en pantalla, en
  emulador y escritorio contra la base de pruebas. Con la aplicación cerrada, lo añadido sin red subió 8 s después de volver.
- **Ronda 1 terminada:** [Codex](docs/operations/validation/fix-2026-12-22-subida-al-reconectar/codex.md) y [Antigravity](docs/operations/validation/fix-2026-12-22-subida-al-reconectar/antigravity.md) piden cambios sobre `696ec8b`.
  Claude Code contrastó los hallazgos leyendo el código, sin reproducirlos todavía. **Nada corregido.**
  - **Dos bloqueantes (R1 y R2 de Codex):** la segunda subida tras un 409 vuelve a leer la familia y la persona activas; y el
    trabajo nuevo se encola detrás de otro que puede llevar horas de espera, también de otra cuenta (H4 de Antigravity).
  - **Ciertos, menores:** cadena de trabajos al editar seguido con red (H2), cambio directo entre dos familias con pendientes (R3),
    400 permanente sin tope de reintentos (R4 y H3), 403 oculto si falla la descarga posterior (R5), pruebas incompletas (R7) y el
    matiz del cambio de familia en `CONTINUAR.md` (H5).
  - **Límite sin pérdida de datos (R6):** si el proceso muere justo tras guardar, sube con el trabajo de 30 minutos o al abrir.
  - **Descartado, H1 de Antigravity (Alta):** el servidor sí responde con el identificador enviado (`discardedFavorite` en
    `SyncService`) y `FavoriteSyncSequencesTest` exige que no quede ningún favorito pendiente. El encargo no incluía ese archivo.
- **Siguiente paso:** corregir con autorización del usuario, con prueba en rojo antes; rehacer la evidencia y pedir la ronda 2.
  Codex y Antigravity discrepan en la cola: Antigravity propone respetar la espera y Codex, no heredarla. Propuesta de Claude Code:
  sustituir el trabajo que espera y encolar detrás solo del que está en marcha.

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
