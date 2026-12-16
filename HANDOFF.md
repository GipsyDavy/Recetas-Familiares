# Relevo operativo

**Tarea activa:** `gov-2026-09-17`

Rama local `codex/piloto-gobernanza-sin-despliegue`. Codex es el único implementador. Claude Code y Google Antigravity ratificaron el diseño y conservan sus revisiones de implementación en la cola del [registro](.agents/review-ledger.yaml).

El primer piloto completó 19 casos obligatorios en 4,577 s sobre `d974900`. Claude Code emitió `APROBADA_CON_RESERVAS` y Google Antigravity `CAMBIOS_REQUERIDOS`. La repetición sobre `7e4425a` completó 26 casos sin fallos ni omisiones en 10,298 s. [Evidencia del piloto](docs/operations/validation/gov-2026-09-17.json)

El registro conserva ambas revisiones pendientes de acreditación. La CI de GitHub y la política del entorno de producción quedan fuera de esta ejecución local. Aplicar la [selección de modelos y esfuerzo](docs/operations/modelos-multiagente.md) al encargo.

## Segunda revisión del piloto

Claude Code (Opus 5.5, esfuerzo alto) y Google Antigravity (Gemini 4 Neon, esfuerzo alto) emitieron `APROBADA_CON_RESERVAS` sobre `7e4425a`. Ambos cerraron los bloqueantes de la primera ronda. Revisaron el diff en solo lectura y citaron la ejecución local de Codex como evidencia comunicada. El usuario autorizó en este turno tanto la corrección como la documentación de modelos y esfuerzo.

Las reservas de confianza de esa ronda motivaron la validación del ancla contra enlaces y otros worktrees, el requisito de una constancia del responsable para commits sin firma y la detección de encabezados ambiguos. La repetición sobre `84cc71b` completó 27 casos sin fallos ni omisiones en 13,139 s. El registro apunta a esa [evidencia vigente](docs/operations/validation/gov-2026-09-17.json). Las firmas operativas, la ampliación de superficies H y la confirmación de perfiles de otros hosts quedan fuera de esta actuación.

## Revisión de los controles de confianza

Claude Code (Opus 5.5, esfuerzo alto) y Google Antigravity (Gemini 4 Neon, esfuerzo alto) emitieron `APROBADA_CON_RESERVAS` sobre `84cc71b`, sin bloqueantes. Los dos dieron por cubiertos el aislamiento frente a enlaces y otros worktrees, el rechazo de las variantes de encabezados señaladas y la constancia de autoría para commits sin firma. La revisión fue estática. La ejecución local de 27 pruebas se registró después del commit revisado.

Las reservas nuevas se refieren a la custodia del ancla entre la comprobación y su uso por Git, a encabezados decorados con Markdown y a la separación operativa entre el responsable y los revisores. Las consultas y la evidencia del piloto no equivalen a informes firmados. El registro sigue en `VALIDADA`.

La comprobación de permisos se hizo con OWASP y VibeSec, más las pruebas negativas del piloto. El escaneo auxiliar quedó inconcluso. Semgrep falló al validar las reglas en su motor y TruffleHog terminó con error sin un resultado verificable en la ejecución directa sin verificación externa.
