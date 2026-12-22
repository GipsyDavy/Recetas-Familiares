# Relevo operativo

**Tarea activa:** `gov-2026-12-22-modelos-claude`

> **[Agente: Claude Code | Modelo: claude-opus-5-6 | Esfuerzo: high | Nivel: H]** · 2026-12-22

## Retomar aquí

Rama `gov/modelos-opus-5-6` desde `main` (`f0c7c6e`), en el worktree `recetas-gov-modelos`. Empezar por
[AGENTS.md §1](AGENTS.md).

- **Qué es:** incorpora Opus 5.6 y Sonnet 5.6 a [modelos-multiagente.md](docs/operations/modelos-multiagente.md), con los
  modelos disponibles en Claude Pro, y recoge la orden del usuario de que Claude Code cambie él mismo su modelo y su
  esfuerzo (`AGENTS.md` §6). Añade qué hacer cuando un filtro de seguridad cambia el modelo. No rebaja ningún mínimo de
  H. Codex y Antigravity no cambian de reglas. El lanzador `Invoke-ClaudeCode.ps1` pasa a los 5.6: el `claude` del terminal
  se actualizó a la 2.1.355 y respondió con ambos modelos.
- **Correcciones aplazadas de `gov-2026-12-20-modelos`, hechas aquí:** se retira la excepción «salvo aceptación expresa
  del usuario» y se remite a `AGENTS.md` §4; la fila de Sol queda acotada a las H que no son de seguridad ni de bajo
  nivel.
- **Siguiente acción:** integrar en `main` por PR con merge commit, solo con la orden del usuario. Estado y veredictos, en el
  [registro](.agents/review-ledger.yaml).
- **Para la próxima revisión de la tabla** (Baja de Codex, ronda 2): al volver de un cambio de modelo por los filtros,
  restaurar el perfil que tenía esa H, incluido `xhigh` si ya estaba justificado, y no siempre `high`.
- **No mezclar:** `feat/lista-compra-manual` (PR #37) y `fix/ws-expulsion-miembro` también editan el registro y este
  archivo. Se integran de una en una y se rebasa la siguiente.
- **Pendiente aparte:** recorte de lo que se lee siempre al arrancar (`CONTINUAR.md` y `CLAUDE.md`), sin aplicar.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.
