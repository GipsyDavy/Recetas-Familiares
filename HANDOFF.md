# Relevo operativo

**Tarea activa:** `gov-2026-12-16`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: DESCONOCIDO | Nivel: H]** · 2026-12-16

## Retomar aquí

Rama local `gov/adaptacion-recetas` en el checkout principal (`C:\Users\GipsyDavy\MAVEN\Recetas Familiares`), sin
upstream. Empezar por [AGENTS.md §1](AGENTS.md).

- **Hecho:**
  - `gov-2026-09-17` cerrada como `SUSTITUIDA`.
  - `gov-2026-12-16` adapta el sistema a Recetas: sin firmas SSH, con `SUSTITUIDA`, suplentes, rondas (máx. 3),
    escaladas, evidencia por tarea, CI informativa y adaptadores de Antigravity.
  - Codex ronda 1: `CAMBIOS_REQUERIDOS` (informe en `docs/operations/validation/gov-2026-12-16/codex.md`).
  - Corregido en `ef13ecd` y `bea1a6f`; evidencia vigente en `9aeb7d8`, 35 de 35 pruebas. Estado `VALIDADA`,
    `blockers_open: 2` hasta que Codex confirme.
- **Pendiente:**
  - revisión de Codex, ronda 2 (tramo nuevo desde `eeea02e`). El intento de las 20:50 falló por cuota agotada hasta
    las 22:05 (16-12); no se emitió veredicto. No hay suplente elegible (Claude Code implementa y Antigravity ya
    revisa): reintentar tras las 22:05, o el usuario decide;
  - revisión de Google Antigravity, ronda 1 (rango completo desde `d40e83a`), por bloque de IDE.

  Ambas sobre `bea1a6f` (evidencia renovada en `9aeb7d8`), con la `Evidencia-SHA256` que figura en el registro. Registrar cada informe en
  `docs/operations/validation/gov-2026-12-16/<agente>.md` con `Task: gov-2026-12-16` y `Agent: <revisor>`.
  Modelos: Codex `gpt-6.2-sol` `high`; Antigravity `gemini-4-carbon` `high`.
- **Seguridad de la conexión:** el informe está fuera de Git, en `.security-reports/2026-12-16-conexion-hetzner-cicd.md`,
  porque el repo es público. Acciones del usuario:
  - contraseña de Hetzner con 2FA;
  - endurecer SSH;
  - mover los secretos de despliegue al entorno `production`;
  - valorar un dominio propio.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- `main` no contiene esta gobernanza. Integrarla requiere la orden del usuario.
- Retirar la variable de sistema `GRADLE_USER_HOME` que apunta a otro proyecto (la de usuario ya es la buena).
