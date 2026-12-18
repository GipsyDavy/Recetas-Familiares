# Relevo operativo

**Tarea activa:** `feat-2026-12-18-lista-compra-cierre`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: high | Nivel: H]** · 2026-12-18

## Retomar aquí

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
- **Siguiente acción (pendiente de Antigravity):** lanzar su revisión, ronda 1 con `gemini-4-carbon` high, en cuanto
  recupere la cuota (19-dic hacia las 22:54). Encargo completo, entradas y pasos en la
  sección «Encargo pendiente de Antigravity» de este archivo. La rama está subida y
  tiene PR abierta en borrador hacia `main`; integrar lo decide y lo hace el usuario cuando Antigravity apruebe.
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
- **Gobernanza:** registro válido; `--authorship` sin aprobar por falta de Antigravity; `--gate` bloquea la
  integración hasta su revisión favorable.
## Encargo pendiente de Antigravity

Ronda 1 sobre `78a0f9b` (evidencia `052bca37…`), preparado por Claude Code el 2026-12-18.

### Cómo lanzarlo (AGENTS.md §7)

1. Preparar un directorio de entrada fuera del repositorio (por ejemplo, en el scratchpad de la sesión) con:
   - `diff-completo.patch`: `git diff e9bb55a48c6318f0291d2f5cda558bf6fab38279 78a0f9bc5a0a8fa513bbe7fb659cec9133cfce56`;
   - `log.txt`: `git log --oneline e9bb55a..HEAD`;
   - `tests.txt`: resumen de `docs/operations/validation/feat-2026-12-18-lista-compra-cierre.json`;
   - `validator.txt`: salida de `validate-review-ledger.mjs --authorship` y `--gate` en el HEAD actual.
2. Sustituir `<DIRECTORIO_DE_ENTRADA>` del encargo de abajo por esa ruta.
3. CLI sin interfaz del plugin ACP de JetBrains
   (`%LOCALAPPDATA%\JetBrains\IntelliJIdea2026.3\acp-agents\antigravity-acp\<versión>\cli_windows_x64.exe`):
   `--print <encargo> --model gemini-4-carbon-high --mode plan --sandbox --settings <json>`, con un JSON cuya
   `permissions.allow` solo tenga órdenes de lectura (`command(git diff*)`, `command(git log*)`,
   `command(git show*)`, `command(Get-Content*)`…). **Nunca** `--dangerously-skip-permissions`. `cli usage` muestra
   la cuota.
4. Commitear el informe literal en `docs/operations/validation/feat-2026-12-18-lista-compra-cierre/antigravity.md`, en nombre de Antigravity (trailer
   `Agent: Google Antigravity`), y actualizar su plaza en el registro: `REVISADA`, `round: 1`, `verdict` y
   `reviewed_commit`. No ejecutar ningún otro script de la rama `archivo/gov-antigravity-2026-09-17`.
5. Si aprueba (APROBADA o APROBADA_CON_RESERVAS) y `--gate` pasa, la tarea puede pasar a `APROBADA`; la fusión en
   `main` la decide el usuario. Si pide cambios, se corrige y empieza su ronda 2 (máximo 3).

### Encargo

```text
Agente: Google Antigravity
Tarea: feat-2026-12-18-lista-compra-cierre (nivel H), sucesora de feat-2026-12-17-lista-compra por orden del usuario tras escalarse su ronda 3. Revisión independiente, ronda 1. Modelo recomendado: gemini-4-carbon, esfuerzo high.
Repositorio: el directorio de trabajo actual (Recetas Familiares), rama feat/lista-compra-manual.
Restricción: SOLO LECTURA. No modifiques, crees ni borres archivos; sin commits, push ni cambios de rama. Si una herramienta pide escribir, no la uses. No leas herztner/ ni archivos .env.
Ámbito (el tuyo en el registro): rango completo `git diff e9bb55a48c6318f0291d2f5cda558bf6fab38279 78a0f9bc5a0a8fa513bbe7fb659cec9133cfce56`. Diseño y riesgo: dominio de las sugerencias (historial, despensa y recetas), privacidad entre familias, textos y ayuda para la familia, y coherencia entre Android, escritorio y la especificación (docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md).
Contexto: lista de la compra escrita a mano con observaciones; sugerencias desde listas anteriores, la despensa y las recetas. Android funciona sin red (Room, sincronización); el escritorio necesita conexión. El servidor cambia (migración V21, bloqueo de la lista al escribir) y se despliega antes de distribuir el APK; lo hace el usuario. Codex revisó sincronización, persistencia e hilos en tres rondas (docs/operations/validation/feat-2026-12-18-lista-compra-cierre/codex.md y su historial). Su ronda 3 acabó con CAMBIOS_REQUERIDOS (un Alta: cursor adelantado frente al 409 de la compra; una Media y una Baja de pruebas) y el usuario aceptó ese riesgo el 2026-12-18 para corregirlo en una tarea H aparte (risk_accepted en .agents/review-ledger.yaml). Esa decisión no es tu ámbito: no la reabras, pero di si la documentación la explica con honestidad.
Criterios:
  1. Sugerencias: orden y deduplicación (historial, despensa, recetas), que nunca mezclen datos de otra familia y que funcionen sin historial.
  2. Privacidad y aislamiento: qué se guarda en el teléfono y en la caché del escritorio, qué se limpia al cambiar de familia o cerrar sesión, logs.
  3. Textos y ayuda: mensajes de error, estados vacíos, «Deshacer», avisos de sincronización incompleta y sin red; lenguaje claro para una familia.
  4. Coherencia: Android, escritorio, especificación y CONTINUAR.md cuentan lo mismo; riesgos residuales documentados con honestidad (incluida la instrucción de sincronizar antes de actualizar).
  5. Proporcionalidad: app familiar de datos de baja sensibilidad. Alta solo para lo que bloquee de verdad; si solo queda riesgo residual aceptable, el veredicto puede ser APROBADA_CON_RESERVAS.
NO ejecutes órdenes de terminal (en este modo cualquier orden aborta la revisión). Usa solo tus herramientas de lectura (read_file, list_dir, grep_search, find_by_name). Claude Code deja en <DIRECTORIO_DE_ENTRADA>: diff-completo.patch, log.txt, tests.txt (resumen de la evidencia) y validator.txt (--authorship y --gate). Indica en tu informe que esa validación la ejecutó Claude Code, no tú.
Formato: responde SOLO con el informe, en español, que empiece exactamente por estas tres líneas:
Commit: 78a0f9bc5a0a8fa513bbe7fb659cec9133cfce56
Evidencia-SHA256: 052bca37a50ca1bb811928992fea7ead98b3e5e04079d649351318f8f63571ba
Veredicto: <APROBADA | APROBADA_CON_RESERVAS | CAMBIOS_REQUERIDOS | RECHAZADA>
Después: modelo y esfuerzo efectivos (o DESCONOCIDO); hallazgos como
  [Severidad: Crítica|Alta|Media|Baja] archivo:línea — propuesta mínima; validación ejecutada y no ejecutada.
Ninguna otra línea puede empezar por "Commit:", "Evidencia-SHA256:" o "Veredicto:".
```

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- Integrar en `main` requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.