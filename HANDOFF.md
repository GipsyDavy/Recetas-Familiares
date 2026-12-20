# Relevo operativo

**Tarea activa:** `feat-2026-12-18-lista-compra-cierre`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: high | Nivel: H]** · 2026-12-20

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

## Contexto de la PR #37

Rama `feat/lista-compra-manual` desde `main` (`e9bb55a`, PR #36 fusionada). Empezar por [AGENTS.md §1](AGENTS.md).

- **Historial:** `rel-2026-12-17-v142` está aprobada y en `main`. La release v1.4.2 sigue en borrador, pendiente de
  la firma del usuario. Las direcciones de interfaz están en `docs/propuestas-interfaz-2026-12-17/`, con A como base.
- **Lista de la compra manual:** Android sin cobertura (Room, SyncWorker; escribe primero en el teléfono con id propio
  y sube por `sync/push`) y escritorio con conexión. Sugerencias de listas anteriores, despensa y recetas. Diseño en
  `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md`, plan en
  `docs/superpowers/plans/2026-12-17-lista-compra-manual.md`. El servidor sí cambia: altas desde la versión 1,
  migración V21 y ACK de listas tras sus productos. Desplegarlo en Hetzner lo hace el usuario.
- **`feat-2026-12-17-lista-compra` (SUSTITUIDA, corte `1b913f5`):** Codex agotó la ronda 3 con CAMBIOS_REQUERIDOS
  (informe en `docs/operations/validation/feat-2026-12-17-lista-compra/codex.md`). Por orden del usuario la sucede
  `feat-2026-12-18-lista-compra-cierre`, con rondas nuevas.
- **Sucesora:** Codex hizo tres rondas sobre ella (informe en
  `docs/operations/validation/feat-2026-12-18-lista-compra-cierre/codex.md` y su historial); la 3, sobre `78a0f9b`
  (evidencia `052bca37…`), acabó con CAMBIOS_REQUERIDOS y un Alta. El usuario aceptó ese riesgo el 2026-12-18 («b»):
  se corrige en la tarea H de recuperación tras un 409 (`risk_accepted` en el registro).
- **Antigravity (2026-12-20):** ronda 1 APROBADA_CON_RESERVAS (una Media y cuatro Bajas, en
  `docs/operations/validation/feat-2026-12-18-lista-compra-cierre/antigravity.md`). La tarea está `APROBADA` y
  `--gate` pasa. **Siguiente acción:** el usuario decide el push y la fusión de la PR #37. Las reservas van en una tarea
  aparte; no tocar sus `owned_paths` antes de integrar.
- **Reservado al usuario:** desplegar el servidor (V21 y el bloqueo de listas) en Hetzner antes de repartir el APK, y
  avisar a la familia de abrir la app con red y esperar a que sincronice antes de instalar la versión nueva; firmar la
  release v1.4.2 (borrador); permiso para una cuenta de prueba en producción si se quiere la prueba manual.
- **Aparte (tarea H propia):** recuperación tras un 409 en recetas, despensa, notas y, ahora también, la compra: un
  cambio confirmado después de que otro cliente avance su cursor queda fuera del pull incremental. Incluye las pruebas de
  concurrencia sin liberación temporal y las pruebas negativas de `restoreItem`. Las altas REST de la despensa también
  empiezan en la versión 0 en el servidor.
- **Modelo y esfuerzo:** Claude Opus 5.5 high; Codex `gpt-6.3-astra` high; Antigravity `gemini-4-carbon` high.
- **Fuera de la tarea:** la prueba manual en el emulador y en la ventana de escritorio necesita una cuenta de prueba en
  el servidor de producción y el permiso del usuario. Más adelante: las direcciones B, C y D y las paletas nuevas
  (`docs/propuestas-interfaz-2026-12-17/`).
## Cierre del sprint (2026-12-18)

- **No tocar `CONTINUAR.md` ni el código de la tarea hasta integrar (solo `HANDOFF.md` y el registro son de coordinación):** están en `owned_paths`, y cambiarlos deja
  obsoleta la evidencia de `78a0f9b`, a la que van ligados el veredicto de Codex y el riesgo aceptado. Tras integrar,
  volcar en `CONTINUAR.md` la ronda 3, el riesgo aceptado, el alcance de la tarea H del 409 y estas pruebas.
- **Pruebas sobre `78a0f9b`:** `pilot.mjs` con salida 0 en backend (PostgreSQL de pruebas), escritorio y Android;
  Android 191 tests, 0 fallos, y assembleDebug OK; SyncControllerTest 26 y ShoppingListControllerTest 5;
  ShoppingListRepositoryHttpTest 16. Mutaciones de las correcciones de la ronda 2 cazadas.
- **Seguridad:** Semgrep + TruffleHog en modo sprint: 0 hallazgos, salida 0. /VibeSec y /security-review revisaron el
  primer bloque del diff. Las correcciones de las rondas 2 y 3 (bloqueo de la lista, familia del alta de escritorio,
  `restoreItem`) las revisó Claude Code a mano con los mismos criterios, sin volver a invocar esas skills: sin
  hallazgos de confianza alta (consultas parametrizadas y por familia, sin logs nuevos).
- **Gobernanza:** registro válido; `--authorship` y `--gate` con salida 0 tras la revisión de Antigravity.

## Revisión pendiente de Claude Code: expulsión y WebSocket

Tarea `fix-2026-12-20-ws-expulsion` (nivel H), rama local `fix/ws-expulsion-miembro` desde `main` (`e9bb55a`), worktree
`C:\Users\GipsyDavy\MAVEN\recetas-ws-expulsion`. Su entrada está en el registro **de esa rama**, no en el de esta.

- **Qué hace:** al confirmarse la expulsión, el servidor cierra todas las sesiones STOMP del usuario (`ChatSessions`).
  Implementó Codex (pedido `gpt-6.3-astra` high; declara `DESCONOCIDO`). Código en `f2169c6`.
- **Validado por Claude Code:** suite completa del backend, 232 pruebas y 0 fallos; Semgrep 0 hallazgos; TruffleHog 0
  secretos verificados. Sin ejecutar: conexiones TCP reales y clientes reales.
- **Antigravity:** ronda 1 CAMBIOS_REQUERIDOS (`gemini-4-neon` high; informe en la rama). Un Alta: posible interbloqueo entre el
  monitor de `Connection` y el `closeLock` de Spring si este cierra la sesión mientras `handleMessage` envía un error. Una
  Media: el cierre síncrono tras el commit puede retener la respuesta y una conexión a la base de datos. Dos Bajas. Sin
  corregir: decide el usuario. Si lo ordena, corrige Codex (`gpt-6.3-astra` high), se regenera la evidencia y empieza
  la ronda 2 de Antigravity. La revisión de Claude Code conviene hacerla sobre ese código corregido.
- **Siguiente acción:** cuando se renueve la cuota de Claude Code, su ronda 1 en una sesión nueva, en solo lectura, con
  `claude-opus-5-5` high (mínimo de H). Diff: `git diff e9bb55a f2169c6` (o el commit corregido). Invocar `/VibeSec` y `/security-review`,
  que no se han ejecutado. Mirar sobre todo:
  - el orden de los monitores de `ChatSessions` y `Connection`, y el cierre que hace Spring;
  - el `SyncTaskExecutor` del canal entrante: latencia y agotamiento de hilos;
  - cómo reaccionan Android, escritorio e iOS al cierre 1008 y al rechazo de SUBSCRIBE (bucle de reconexión);
  - que las pruebas cubran las carreras de CONNECT y SUBSCRIBE.

  El informe va en `docs/operations/validation/fix-2026-12-20-ws-expulsion/claude-code.md` de esa rama.
- **Al integrar:** las dos ramas editan el registro. Tras fusionar la PR #37 hay que rebasar esta sobre `main`, regenerar
  la evidencia y comprobar si las revisiones siguen siendo válidas.
- **Otros cortes pendientes (tarea H aparte, según Codex):** logout, restablecer contraseña, borrar la cuenta, cambios de
  correo o contraseña temporal por un administrador y caducidad del JWT tampoco cierran las sesiones abiertas.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: usar el de `~/.m2/wrapper/dists/apache-maven-3.9.11/<hash>/bin`.
