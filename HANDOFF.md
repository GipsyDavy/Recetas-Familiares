# Relevo operativo

**Tarea activa:** `fix-2026-12-22-recetas-guardado`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-22

## Retomar aquí

Rama local `fix/recetas-guardado`, en el worktree `recetas-lista-compra`, desde `main` (`669ed1e`, etiqueta `v1.5.0`). Empezar por
[AGENTS.md §1](AGENTS.md). Es el sprint 2.1 de la [hoja de ruta](docs/roadmap.md), por orden del usuario del 2026-12-22 («Sí, hazlo todo»).

- **Anterior:** la 1.5.0 está publicada y su aviso, activo. La PR #37 se cerró sin fusionar y el borrador de la 1.4.2 se borró.
- **Fallos:** al crear, un error posterior al alta crea otra receta; al editar sin red se pierden los ingredientes y pasos cambiados, y la
  nota de un ingrediente se pierde siempre.
- **Diseño:** como la compra, la receta y su contenido se guardan primero en Room, con identificador propio y en una transacción, y los sube
  la sincronización. Solo Android.
- **Siguiente paso:** reproducir los fallos con pruebas, corregir, validar y, con autorización del usuario, enviar la ronda 1 a Codex y a
  Antigravity.
- **Reservado al usuario:** enviar a revisión, subir la rama, fusionar y publicar.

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
