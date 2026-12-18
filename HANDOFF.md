# Relevo operativo

**Tarea activa:** `feat-2026-12-18-lista-compra-cierre`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: high | Nivel: H]** · 2026-12-18

## Retomar aquí

Rama `feat/lista-compra-manual` desde `main` (`e9bb55a`, PR #36 fusionada). Empezar por [AGENTS.md §1](AGENTS.md).

- **Historial:** `rel-2026-12-17-v142` está aprobada y en `main`. La release v1.4.2 sigue en borrador, pendiente de
  la firma del usuario. Las direcciones de interfaz están en `docs/propuestas-interfaz-2026-12-17/`, con A como base.
- **Lista de la compra manual:** Android sin cobertura (Room, SyncWorker; escribe primero en el teléfono con id propio
  y sube por `sync/push`) y escritorio con conexión. Sugerencias de listas anteriores, despensa y recetas. Diseño en
  `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md`, plan en
  `docs/superpowers/plans/2026-12-17-lista-compra-manual.md`. El servidor sí cambia: altas desde la versión 1,
  migración V21 y ACK de listas tras sus productos. Desplegarlo en Hetzner lo hace el usuario.
- **`feat-2026-12-17-lista-compra` (SUSTITUIDA, corte `1b913f5`):** Codex agotó la ronda 3 con CAMBIOS_REQUERIDOS
  (informe en `docs/operations/validation/feat-2026-12-17-lista-compra/codex.md`). Por orden del usuario la sucede
  `feat-2026-12-18-lista-compra-cierre`, con rondas nuevas.
- **Siguiente acción:** corregir los tres Alta (ACK de la lista tocada solo por productos; un 409 con el cursor
  retenido pisa ediciones válidas; filas antiguas con versión 0 en Room pueden pisar o resucitar datos remotos) y los
  cuatro Media (lote leído en una transacción; borrado remoto de la lista con productos pendientes; pull cortado por el
  límite de páginas; marcar en el escritorio con PUT y recarga por separado). Después evidencia, Codex ronda 1,
  `/security-review` y PR. Integrar en `main` lo decide el usuario.
- **Revisiones:** Codex (sincronización, persistencia, hilos, aislamiento) y Google Antigravity (diseño, dominio,
  privacidad, textos; rango completo). Antigravity no tiene cuota hasta el 19-dic hacia las 22:54 y no hay suplente
  elegible: su encargo se prepara sobre el commit final de la sucesora y se lanza al recuperar la cuota.
- **Aparte:** el 409 que descarta pendientes válidos en recetas, despensa y notas es una tarea H propia; las altas
  REST de la despensa también empiezan en la versión 0 en el servidor.
- **Modelo y esfuerzo:** Claude Opus 5.5 high; Codex `gpt-6.3-astra` high; Gemini 4 Neon xhigh.
- **Fuera de la tarea:** la prueba manual en el emulador y en la ventana de escritorio necesita una cuenta de prueba en
  el servidor de producción y el permiso del usuario.
## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.