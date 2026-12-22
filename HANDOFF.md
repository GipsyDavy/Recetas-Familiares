# Relevo operativo

**Tarea activa:** `fix-2026-12-20-ws-expulsion`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-22

## Retomar aquí

Rama `fix/ws-expulsion-miembro`, en el worktree `recetas-ws-expulsion`. Empezar por [AGENTS.md §1](AGENTS.md).

- **Qué es:** al expulsar a un miembro de la familia se corta su chat en todos sus dispositivos. Implementa Codex.
- **Punto de corte:** la rama se rehízo el 2026-12-22 sobre `main` (`e8a044f`), con los mismos commits y el código idéntico.
  La anterior está en `backup/ws-expulsion-pre-main` (`69c9083`, solo local). Evidencia renovada sobre `b2643a1`. Estado y
  veredictos, en el [registro](.agents/review-ledger.yaml).
- **Siguiente acción:** ronda 3 de Google Antigravity (`gemini-4-neon` high), con autorización del usuario para enviarla. Es la
  última que admite el registro. Entradas y encargo en `.superpowers/revision-3/` (local).
- **Después:** PR hacia `main` con merge commit y la orden del usuario. **Fusionar despliega solo en producción**, porque
  cambia `backend/` (`.github/workflows/backend-ci-cd.yml`): la orden debe cubrir las dos cosas.
- **No mezclar:** `feat/lista-compra-manual` (PR #37) también edita el registro y este archivo. Se rebasa después de esta.

## Pendiente en tareas aparte

- Bucle de reconexión de Android y escritorio tras el cierre 1008, y borrado de cuenta que no corta el chat. Detalle en el
  [informe de Claude Code](docs/operations/validation/fix-2026-12-20-ws-expulsion/claude-code.md).
- Reservas de Antigravity a la PR #37, los demás cortes de sesión que faltan y la recuperación tras un 409.
- **Para la próxima revisión de la tabla de modelos** (Baja de Codex): al volver de un cambio de modelo por los filtros,
  restaurar el perfil que tenía esa H, incluido `xhigh` si ya estaba justificado, y no siempre `high`.
- Recorte de lo que se lee siempre al arrancar (`CONTINUAR.md` y `CLAUDE.md`), sin aplicar.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC. Hay un Maven 3.9.11 en
  `%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.11\<hash>\bin`. La suite del backend necesita además `DB_TEST_*` y el
  túnel WireGuard activo.
