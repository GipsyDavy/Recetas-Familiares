# Relevo operativo

**Tarea activa:** `fix-2026-12-20-ws-expulsion`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: high | Nivel: H]** · 2026-12-17

## Punto de corte 2026-12-20: empezar aquí

El usuario pidió que baste con decir «continúa», a cualquier agente, para seguir desde este punto. Esta sección manda
sobre el resto del archivo. Nada está en marcha y no hay cambios sin commitear. No fusionar, desplegar ni hacer push sin
su orden.

| Trabajo | Dónde | Estado |
|---|---|---|
| A. WebSocket al expulsar, `fix-2026-12-20-ws-expulsion` (H) | rama local `fix/ws-expulsion-miembro`, worktree `C:\Users\GipsyDavy\MAVEN\recetas-ws-expulsion`, código `f2169c6` | `VALIDADA`; Antigravity ronda 1 CAMBIOS_REQUERIDOS; falta la revisión de Claude Code |
| B. PR #37, lista de la compra (H) | rama `feat/lista-compra-manual`, checkout principal, 2 commits locales sin subir | `APROBADA`; en conflicto con `main` desde la PR #39 (`f0c7c6e`) |

**Modelos:** antes de cada paso, leer la tabla vigente, que está en `main` y no en estas ramas:
`git show origin/main:docs/operations/modelos-multiagente.md`.

**Pasos, en este orden:**

1. **A, corregir (Codex, `gpt-6.3-astra` high, con escritura solo en ese worktree).** El informe con las propuestas es
   `docs/operations/validation/fix-2026-12-20-ws-expulsion/antigravity.md` de esa rama. Hallazgos en `ChatSessions.java`:
   - Alta: interbloqueo entre `synchronized (connection)` y el `closeLock` de Spring. No retener el monitor durante
     `handleMessage` ni `afterConnectionClosed`; prueba que lo reproduzca.
   - Media: `disconnect()` de todas las sesiones primero y el cierre del transporte fuera del hilo del commit.
   - Bajas: sincronizar `preSend` solo en CONNECT, descartar sesiones ya cerradas y documentar el límite del
     `SyncTaskExecutor`.

   Solo en los `owned_paths` de la tarea, con pruebas primero. Codex no lee `herztner/` ni archivos `.env`. Nadie ha
   contrastado aún el hallazgo Alto con el código de Spring: confirmarlo antes de corregir.
2. **A, validar.** Commit con `Agent: Codex`; suite completa con `pilot.mjs --task fix-2026-12-20-ws-expulsion` (unos 11
   minutos; necesita `mvn` en el `PATH` y `DB_TEST_*`, que Codex no tiene: las carga Claude Code o el usuario);
   `run-security-scan.ps1`; registrar `validated_commit`, `evidence_sha256` y la ronda 2 en `PENDIENTE`.
3. **A, ronda 2 de Antigravity** (`gemini-4-neon` high). Por CLI en modo `plan` y `--sandbox`. En un worktree, la CLI
   deniega la lectura salvo que `permissions.allow` incluya `read_file(<worktree>/**)` y `read_file(<entradas>/**)`.
   Nunca `--dangerously-skip-permissions`.
4. **A, ronda 1 de Claude Code** (`claude-opus-5-5` high) sobre el código corregido, con `/VibeSec` y `/security-review`.
   Los puntos que debe mirar están más abajo, en «Revisión pendiente de Claude Code».
5. **B, proponer al usuario cómo integrar `main` y esperar su visto bueno.** Chocan `.agents/review-ledger.yaml` y
   `HANDOFF.md`. Un rebase cambia los SHA que cita el registro (`validated_commit`, `reviewed_commit`) y un merge con
   cambios propios lo rechaza el validador (`AGENTS.md` §5). La rama A choca con `main` solo en el registro: mismo
   problema.

**Según quién continúe:** Claude Code, desde el paso 1, encargando a Codex y Antigravity. Codex, el paso 1 directamente y
parar antes de las revisiones. Antigravity, nada hasta que exista la evidencia del paso 2; no puede cerrar el paso 4.

**Después, en tareas aparte:** las reservas de Antigravity a la PR #37; los demás cortes de sesión que faltan; la
recuperación tras un 409.

## Contexto anterior (rel-2026-12-17-v142, ya en `main`)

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