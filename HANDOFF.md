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
  veredicto en la anterior. 63 pruebas, 53 mutaciones en rojo, Semgrep y TruffleHog sin hallazgos.
- **Ronda 1 de Codex (sobre `d1e907f`):** `CAMBIOS_REQUERIDOS`: el Alta de merges resuelto; la Baja de rondas parcial
  (una `REVISADA` sin veredicto aún resolvía la ronda). Corregido: solo un veredicto válido resuelve una ronda. 63
  pruebas, 54 mutaciones en rojo, Semgrep y TruffleHog sin hallazgos. Evidencia vigente sobre `5ebacb4`. Antigravity no llegó a revisar: cuota agotada.
- **Revisiones:** Codex `APROBADA` en ronda 2; Google Antigravity `APROBADA_CON_RESERVAS` en ronda 1 (una Baja: un
  merge limpio que combina rutas no H bajo una tarea aprobada falla cerrado; basta rebasar la rama). Tarea `APROBADA`.
- **Pendiente:** integrar en `main` por PR con merge commit (autorizado por el usuario).
- **Seguridad de la conexión:** el informe y las acciones pendientes del usuario están fuera de Git, en
  `.security-reports/`. Aplazadas por el usuario.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.