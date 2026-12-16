# Revisión de Codex · gov-2026-12-16 · ronda 1

Commit: 14ff55964fba0d3af8ba26a9617880b95445e160
Evidencia-SHA256: ead1cce152d4199a40d649c952a97b38d3778d09d94c47ae373d41ce08cfbff7
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

Canal: plugin de Codex en Claude Code, sin escritura. Solicitado `gpt-6.2-sol` con esfuerzo `high`; el runtime no
expuso el modelo ni el esfuerzo efectivos. Claude Code transcribe el informe sin cambios de fondo.

## Hallazgos

- [Severidad: Alta] `scripts/agents/governance/validate-review-ledger.mjs:279`. Verificar que el último commit que
  modificó cada informe lleva el `Task` del informe y el `Agent` del revisor efectivo. `commitErrors` decide la autoría
  por la tarea del commit: una tarea ajena con `docs/operations` en su ámbito puede escribir el informe de Codex con
  `Agent: Google Antigravity` sin rechazo. El validador histórico solo comprueba el contenido. Así, una H puede figurar
  como `REVISADA` o `APROBADA` sin dos informes comprometidos por sus revisores.
- [Severidad: Alta] `validate-review-ledger.mjs:303`. Exigir que la sucesora cubra los cambios H pendientes de revisión
  que sigan presentes, o comprobar que se retiraron. Se acepta como sucesora cualquier tarea existente sin ciclos y se
  omiten la evidencia y los informes de la sustituida. El rango de la sucesora empieza en `eeea02e`, después de los
  commits del piloto: su revisión puede dejar fuera código heredado que aún se integraría.
- [Severidad: Media] `validate-review-ledger.mjs:304`. Fijar `end_commit` en la primera transición a `SUSTITUIDA` y
  validar esa transición en el historial del registro. Hoy se puede mover el corte a un commit posterior. Falta exigir
  que `end_commit` descienda de `base_commit`.
- [Severidad: Media] `validate-review-ledger.mjs:101`. Validar por separado la unicidad e independencia de titulares y
  revisores efectivos: una H acepta dos plazas con `agent: Codex` si una tiene a Claude Code como suplente. Además,
  `commitErrors` usa el suplente del registro final para clasificar informes históricos.
- [Severidad: Media] `validate-review-ledger.mjs:114`. Comprobar la progresión de rondas en el historial y exigir
  `requested_by` en todos los estados. Una revisión puede reabrirse con `round: 3` o sin `round` sin escalar; las
  ramas `REVISADA` y `PENDIENTE_INTERVENCION_HUMANA` aceptan la ausencia de `requested_by` y valores vacíos.
- [Severidad: Media] `scripts/agents/governance/pilot.mjs:20`. Usar `git status --porcelain --untracked-files=all`:
  con `status.showUntrackedFiles=no` el piloto emite evidencia con archivos sin seguimiento.
- [Severidad: Baja] `scripts/agents/governance/governance.test.mjs:208`. Añadir una aprobación completa con rutas exactas
  y dos commits de informe, y el caso negativo con otro `Task` o `Agent`; cubrir el desplazamiento de `end_commit` y la
  reapertura repetida en la ronda 3.

Notas: `REVISADA` admite veredictos desfavorables y `APROBADA` exige favorables y cero bloqueantes (correcto en
código). Ciclos y tarea activa SUSTITUIDA, implementados. `pilot.mjs` rechaza main, master y HEAD separado y restringe
el identificador. El workflow excluye main, declara `contents: read`, no persiste credenciales ni usa secretos. Sin
referencias activas a las firmas retiradas.

## Validación

- Ejecutada: `validate-review-ledger.mjs --authorship` → código 0 sobre `8cf02e8` (scripts y workflow idénticos a
  `14ff559`); SHA-256 de la evidencia coincide. `governance.test.mjs` filtrado: 24 de 24.
- No ejecutada: seis casos de integración (EPERM y `pwsh` ausente en la ejecución de solo lectura), el piloto y el
  workflow en GitHub Actions. Sin cambios en archivos, commits, push ni cambios de rama.
