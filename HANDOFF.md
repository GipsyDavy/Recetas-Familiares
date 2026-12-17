# Relevo operativo

**Tarea activa:** `gov-2026-12-17-merges`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: high | Nivel: H]** · 2026-12-17

## Retomar aquí

Rama `gov/merges-rondas` desde `main` (`58ea7f8`, PR #31 fusionada). Empezar por [AGENTS.md §1](AGENTS.md).

- **Historial:** la gobernanza multiagente está en `main`. `gov-2026-12-16-cierre` se aprobó con el riesgo de la
  plaza de Codex aceptado por el usuario (ronda 3 agotada): un Alta (un merge automático puede llevar un cambio a una
  ruta H sin que el validador vea esas rutas) y una Baja (una plaza puede avanzar de ronda sin veredicto).
- **`gov-2026-12-17-merges`** corrige ambos: el validador lista las rutas que un merge cambia respecto de ambos padres
  y una plaza solo avanza de ronda tras un veredicto.
- **Implementación:** `git.mjs` lista en un merge las rutas que difieren de ambos padres (`diff-tree -c`); un merge
  limpio que combina las dos ramas en una ruta H se rechaza (rebasar la rama). Una plaza solo pasa de ronda tras un
  veredicto en la anterior. 63 pruebas, 53 mutaciones en rojo, Semgrep y TruffleHog sin hallazgos. Evidencia vigente sobre `d1e907f`.
- **Pendiente:** revisiones de Codex y Google Antigravity.
- **Seguridad de la conexión:** el informe y las acciones pendientes del usuario están fuera de Git, en
  `.security-reports/`. Aplazadas por el usuario.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.