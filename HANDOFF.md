# Relevo operativo

**Tarea activa:** `gov-2026-09-17`

Rama local `codex/piloto-gobernanza-sin-despliegue`. Codex es el único implementador. Claude Code y Google Antigravity ratificaron el diseño y conservan sus revisiones de implementación en la cola del [registro](.agents/review-ledger.yaml).

El primer piloto completó 19 casos obligatorios en 4,577 s sobre `d974900`. Claude Code emitió `APROBADA_CON_RESERVAS` y Google Antigravity `CAMBIOS_REQUERIDOS`. La repetición sobre `7e4425a` completó 26 casos sin fallos ni omisiones en 10,298 s. [Evidencia del piloto](docs/operations/validation/gov-2026-09-17.json)

El registro conserva ambas revisiones pendientes de acreditación. La CI de GitHub y la política del entorno de producción quedan fuera de esta ejecución local. Aplicar la [selección de modelos y esfuerzo](docs/operations/modelos-multiagente.md) al encargo.

## Segunda revisión del piloto

Claude Code (Opus 5.5, esfuerzo alto) y Google Antigravity (Gemini 4 Neon, esfuerzo alto) emitieron `APROBADA_CON_RESERVAS` sobre `7e4425a`. Ambos cerraron los bloqueantes de la primera ronda. Revisaron el diff en solo lectura y citaron la ejecución local de Codex como evidencia comunicada. El usuario autorizó en este turno tanto la corrección como la documentación de modelos y esfuerzo.

Las reservas para ampliar el piloto incluyen el ancla frente a enlaces duros y otros worktrees, el límite de la comparación de huellas frente a implementaciones sin firma, encabezados de informe con variantes de mayúsculas o sangría, archivos H adicionales y la confirmación de los perfiles del lanzador en el host. Los veredictos de consulta se recibieron por separado. Sin firmas de los revisores acreditadas en el ancla, el estado del registro sigue siendo `VALIDADA`.

La comprobación de permisos se hizo con OWASP y VibeSec, más las pruebas negativas del piloto. El escaneo auxiliar quedó inconcluso. Semgrep falló al validar las reglas en su motor y TruffleHog terminó con error sin un resultado verificable en la ejecución directa sin verificación externa.
