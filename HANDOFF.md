# Relevo operativo

**Tarea activa:** `gov-2026-12-20-modelos`

> **[Agente: Claude Code | Modelo: claude-sonnet-5-5 | Esfuerzo: medium | Nivel: H]** · 2026-12-20

## Retomar aquí

Rama `docs/modelos-esfuerzo-2026-12-20` desde `main` (`e9bb55a`). Empezar por [AGENTS.md §1](AGENTS.md).

- **Qué es:** actualiza [modelos-multiagente.md](docs/operations/modelos-multiagente.md) con los modelos y esfuerzos
  de Google AI Pro, ChatGPT Plus y Claude Pro, y hace que `AGENTS.md` §6 exija leer la tabla en cada tarea. No
  rebaja ningún mínimo de H. El lanzador `Invoke-ClaudeCode.ps1` no cambia.
- **Estado:** `VALIDADA` sobre `b209cba` (suite de gobernanza 63/63). Codex ronda 1: CAMBIOS_REQUERIDOS (2 Medias, 2 Bajas), corregidas; faltan Codex ronda 2 y Antigravity ronda 1, en
  solo lectura: Codex y Google Antigravity (encargos en el registro). Modelo y esfuerzo recomendados: Codex
  `gpt-6.2-sol` `high` y Antigravity `gemini-4-carbon` `high`.
- **Siguiente acción:** lanzar las dos revisiones; si salen favorables, `APROBADA` y PR hacia `main`
  (fusionar requiere la orden del usuario, `AGENTS.md` §8).
- **Pendiente aparte:** propuesta de recorte de lo que se lee siempre al arrancar (`CONTINUAR.md` 7.288 líneas y
  `CLAUDE.md` 1.040), sin aplicar. La tarea de la lista de la compra sigue en `feat/lista-compra-manual`.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.
