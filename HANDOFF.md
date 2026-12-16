# Relevo operativo

**Tarea activa:** `gov-2026-12-16`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: DESCONOCIDO | Nivel: H]** · 2026-12-16

## Retomar aquí

Rama local `gov/adaptacion-recetas` en el checkout principal (`C:\Users\GipsyDavy\MAVEN\Recetas Familiares`), creada
sobre `codex/piloto-gobernanza-sin-despliegue` (`eeea02e`). Sin upstream. Empezar por [AGENTS.md §1](AGENTS.md).

- **Hecho:** `gov-2026-09-17` cerrada como `SUSTITUIDA`. La nueva `gov-2026-12-16` adapta el sistema a Recetas:
  retira firmas SSH y custodias, añade `SUSTITUIDA`, suplentes por cuota, rondas (máx. 3), escaladas al usuario,
  evidencia por tarea (`pilot.mjs --task`), CI informativa en ramas de trabajo, adaptadores de Antigravity,
  lecciones operativas y contexto permanente. Auditoría previa: [auditoria-multiagente-2026-12-16.md](docs/operations/auditoria-multiagente-2026-12-16.md).
- **Siguiente acción:** ver el estado de la tarea en el [registro](.agents/review-ledger.yaml). Si está `VALIDADA`,
  lanzar las dos revisiones pendientes (Codex por plugin, Antigravity con bloque de IDE) según
  [el procedimiento](docs/operations/piloto-gobernanza.md) §3. Modelo recomendado: Codex `gpt-6.2-sol` `high`;
  Antigravity `gemini-4-carbon` `high`.
- **Después:** revisión de seguridad de la conexión (Desktop por WireGuard, Android por URL pública), Hetzner y CI/CD,
  y estudio de WireGuard embebido en los instaladores como mejora. Claude Code, `claude-opus-5-5` `high`.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- `main` no contiene esta gobernanza. Integrarla requiere la orden del usuario.
- `CONTINUAR.md` mantiene el estado del producto; pendiente de producto conocido: la ayuda de Android promete un icono
  que ya no existe (ver `CONTINUAR.md`).
