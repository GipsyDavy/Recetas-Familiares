# Relevo operativo

**Tarea activa:** `feat-2026-12-17-lista-compra`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: high | Nivel: H]** · 2026-12-17

## Retomar aquí

Rama `feat/lista-compra-manual` desde `main` (`e9bb55a`, PR #36 fusionada). Empezar por [AGENTS.md §1](AGENTS.md).

- **Historial:** `rel-2026-12-17-v142` está aprobada y en `main`. La release v1.4.2 sigue en borrador, pendiente de
  la firma del usuario. Las direcciones de interfaz están en `docs/propuestas-interfaz-2026-12-17/`, con A como base.
- **`feat-2026-12-17-lista-compra`:** lista de la compra manual en Android (sin cobertura, con Room y SyncWorker) y en
  escritorio (con conexión). Incluye sugerencias de listas anteriores, de la despensa y de las recetas, y la ayuda
  corregida. Diseño en `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md`, plan en
  `docs/superpowers/plans/2026-12-17-lista-compra-manual.md`. El servidor no cambia.
- **Nivel H:** toca la sincronización sin red, Room, cachés locales, `Repositories.kt` y `AppContext.java`. La
  implementación se hizo primero como M por error. El usuario autorizó corregir el `Task:` de esos commits, que no
  estaban subidos, y la tarea se abre aquí.
- **Revisiones:** Codex (persistencia, sincronización, hilos y aislamiento entre familias) y Google Antigravity (diseño,
  dominio, privacidad y textos). Antigravity no tiene cuota hasta el 19-dic hacia las 22:54 y no hay suplente elegible:
  su plaza espera a la cuota.
- **Siguiente acción:** VALIDADA sobre `946b72c` (Android 158 pruebas, escritorio 164 con 1 omitida). Faltan la revisión de Codex y `/security-review`, y después PR. Integrar en
  `main` lo decide el usuario. Modelo y esfuerzo: Claude Opus 5.5 high; Codex `gpt-6.3-astra` high; Gemini 4 Neon
  xhigh.
- **Fuera de la tarea:** la prueba manual en el emulador y en la ventana de escritorio necesita una cuenta de prueba en
  el servidor de producción y el permiso del usuario.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.