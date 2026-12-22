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
- **Siguiente paso:** ronda 1 de Codex y de Antigravity, con autorización del usuario para enviarlas. Después, PR y fusión con sus
  propias órdenes, y publicar la 1.5.0.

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
