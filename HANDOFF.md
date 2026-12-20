# Relevo operativo

**Tarea activa:** `gov-2026-12-20-modelos`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: high | Nivel: H]** · 2026-12-20

## Retomar aquí

Rama `docs/modelos-esfuerzo-2026-12-20` desde `main` (`e9bb55a`). Empezar por [AGENTS.md §1](AGENTS.md).

- **Qué es:** actualiza [modelos-multiagente.md](docs/operations/modelos-multiagente.md) con los modelos y esfuerzos
  de Google AI Pro, ChatGPT Plus y Claude Pro, y hace que `AGENTS.md` §6 exija leer la tabla en cada tarea. No
  rebaja ningún mínimo de H. El lanzador `Invoke-ClaudeCode.ps1` no cambia.
- **Estado:** `APROBADA`, con evidencia sobre `e187c39` (suite de gobernanza 63/63). La primera implementación se hizo con Sonnet 5.5
  `medium`, por debajo del mínimo de una H; Opus 5.5 `high` (esfuerzo seleccionado por el usuario) la repasó entera y la
  corrigió en ese commit.
- **Revisiones:** Antigravity ronda 2 `APROBADA`. Codex agotó la ronda 3 con CAMBIOS_REQUERIDOS (una Media y una Baja): plaza
  escalada al usuario.
- **Riesgo aceptado (2026-12-20, «Acepto, fusiona»):** la Media y la Baja de Codex, textos que ya estaban en `main`. En la
  próxima revisión de la tabla: retirar la excepción genérica «salvo aceptación expresa del usuario» y remitir a
  `AGENTS.md` §4; acotar la fila de Sol a las H que no son de seguridad o bajo nivel.
- **Siguiente acción:** integrar en `main` por PR con merge commit (autorizado). Después, `feat/lista-compra-manual` y
  `fix/ws-expulsion-miembro` incorporan `main` para ver la política.
- **No mezclar:** esta rama no comparte commits con `feat/lista-compra-manual` ni con `fix/ws-expulsion-miembro`.
  Las tres editan el registro y `HANDOFF.md`: se integran de una en una y se rebasa la siguiente.
- **Pendiente aparte:** propuesta de recorte de lo que se lee siempre al arrancar (`CONTINUAR.md` 7.288 líneas y
  `CLAUDE.md` 1.040), sin aplicar. La tarea de la lista de la compra sigue en `feat/lista-compra-manual`.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.
