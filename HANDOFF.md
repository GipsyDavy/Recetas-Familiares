# Relevo operativo

**Tarea activa:** `rel-2026-12-17-v142`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: high | Nivel: H]** · 2026-12-17

## Retomar aquí

Rama `rel/v1.4.2` desde `main` (`79235e9`, PR #33 fusionada). Empezar por [AGENTS.md §1](AGENTS.md).

- **Historial:** `gov-2026-12-17-merges` está en `main` (PR #32, `115f951`). La ayuda de Android ya no promete un icono
  que no existe (PR #33, `79235e9`), pero la familia tiene instalada la v1.4.1.
- **`rel-2026-12-17-v142`** sube Android a la 1.4.2 (`versionCode` 5) para llevarle ese arreglo. Desktop no cambia.
  `build.gradle.kts` es ruta H: dos revisiones independientes antes de integrar. Evidencia vigente sobre `a638147`
  (suite de Android en verde); `gradle :app:clean assembleDebug` OK en la rama (APK debug de 24,2 MB).
- **Revisiones:** Codex `APROBADA_CON_RESERVAS` (una Baja: anotar en este relevo `assembleDebug` y la recomendación
  de modelo, ya hecho) y Google Antigravity `APROBADA`, ambas en ronda 1 sobre `a638147`. Tarea `APROBADA`.
- **Siguiente acción:** integrar en `main` por PR con merge commit (autorizado). Después, el usuario firma
  (`gradle :app:clean :app:assembleRelease`) y publica la release en borrador. Modelo y esfuerzo recomendados para
  las maquetas de la fase creativa: Claude Opus 5.5 con esfuerzo máximo; revisiones: Codex `gpt-6.2-sol` high y Gemini 4
  Carbon high.
- **Fuera de la tarea:** firmar el APK y publicar la release son del usuario (`AGENTS.md` §8). Claude Code deja un
  build sin firmar, el comando de firma y la release en borrador.
- **Auditoría del proyecto:** `docs/auditoria-2026-12-17/` (PR #34). Siguiente paso tras esta tarea: maquetas de las
  direcciones de diseño para que el usuario elija.
- **Seguridad de la conexión:** el informe y las acciones pendientes del usuario están fuera de Git, en
  `.security-reports/`. Aplazadas por el usuario.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.