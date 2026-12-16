# Relevo operativo

**Tarea activa:** `gov-2026-12-16`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: DESCONOCIDO | Nivel: H]** · 2026-12-16

## Retomar aquí

Rama local `gov/adaptacion-recetas` en el checkout principal, sin upstream. Empezar por [AGENTS.md §1](AGENTS.md).

- **Hecho:**
  - `gov-2026-09-17` cerrada como `SUSTITUIDA`.
  - `gov-2026-12-16` adapta el sistema a Recetas.
  - Ronda 1 de Codex y de Antigravity: `CAMBIOS_REQUERIDOS`. Los informes están en
    `docs/operations/validation/gov-2026-12-16/`.
  - Ronda 3 de correcciones (hallazgos de Antigravity):
    - merges de PR limpios;
    - perfiles de evidencia de producto;
    - techo de aprobación;
    - independencia de la cadena de sustituciones (`inherited_review`);
    - cola por suplente;
    - superficies H ampliadas;
    - documentos corregidos.
  - Pruebas de gobernanza: 42 de 42. Implementación en `a19eb82`; evidencia vigente registrada en el ledger
    (`VALIDADA`, `blockers_open: 7` hasta que los revisores confirmen).
- **Pendiente:**
  - Codex, ronda 2 (tramo nuevo desde `eeea02e`), por el plugin, cuando haya cuota;
  - Antigravity, ronda 2 (rango completo), por su CLI sin interfaz con las entradas preparadas en archivos (`AGENTS.md` §7).

  Registrar cada informe en `docs/operations/validation/gov-2026-12-16/<agente>.md` con `Task: gov-2026-12-16` y
  `Agent: <revisor>`. Modelos: Codex `gpt-6.2-sol` `high`; Antigravity `gemini-4-carbon` `high`.
- **Seguridad de la conexión:** el informe y las acciones pendientes del usuario están fuera de Git, en
  `.security-reports/`.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- `main` no contiene esta gobernanza. Integrarla requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.
