# Relevo operativo

**Tarea activa:** `gov-2026-12-20-modelos`

> **[Agente: Claude Code | Modelo: claude-sonnet-5-5 | Esfuerzo: medium | Nivel: H]** · 2026-12-20

## Retomar aquí

Rama `docs/modelos-esfuerzo-2026-12-20` desde `main` (`e9bb55a`). Empezar por [AGENTS.md §1](AGENTS.md).

- **Qué es:** actualiza [modelos-multiagente.md](docs/operations/modelos-multiagente.md) con los modelos y esfuerzos
  de Google AI Pro, ChatGPT Plus y Claude Pro, y hace que `AGENTS.md` §6 exija leer la tabla en cada tarea. No
  rebaja ningún mínimo de H. El lanzador `Invoke-ClaudeCode.ps1` no cambia.
- **Estado:** aparcada el 2026-12-20 por cuota de Claude Code. Evidencia sobre `b209cba` (63/63). Codex ronda 2:
  CAMBIOS_REQUERIDOS (una Media y una Baja). Antigravity ronda 1: APROBADA_CON_RESERVAS. Informes en
  `docs/operations/validation/gov-2026-12-20-modelos/`.
- **Media abierta:** la implementación se hizo con Claude Sonnet 5.5 (esfuerzo pedido `medium`), por debajo del mínimo
  de una H. El usuario eligió rehacerla con Opus 5.5 `high`; ese repaso **no se ha hecho todavía**.
- **Siguiente acción**, en una sesión nueva con Opus 5.5 `high` y con cuota: repasar el diff de `e9bb55a..b209cba`,
  corregir la Baja («Opus se reserva para las puertas finales») y las reservas de Antigravity en **un solo commit**,
  renovar la evidencia y lanzar Codex ronda 3 (la última) y Antigravity ronda 2. Fusionar requiere la orden del usuario.
- **No mezclar:** esta rama no comparte commits con `feat/lista-compra-manual` ni con `fix/ws-expulsion-miembro`.
  Las tres editan el registro y `HANDOFF.md`: se integran de una en una y se rebasa la siguiente.
- **Pendiente aparte:** propuesta de recorte de lo que se lee siempre al arrancar (`CONTINUAR.md` 7.288 líneas y
  `CLAUDE.md` 1.040), sin aplicar. La tarea de la lista de la compra sigue en `feat/lista-compra-manual`.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.
