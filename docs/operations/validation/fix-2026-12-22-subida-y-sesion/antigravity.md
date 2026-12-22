Commit: 5a727b27881e5c22b5f75e3daf4b962fefbf967c
Evidencia-SHA256: e05e7f787915fe0bcfb6ba4693f36ac1b7f2cfe4b1e066bd7baedb3f753e4bb3
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh · Efectivo: Gemini Neon, esfuerzo xhigh]

Revisión de diseño y riesgo (ronda 2, solo lectura) de `fix-2026-12-22-subida-y-sesion` sobre el rango completo de la tarea `48f58b835bfa4cf42fc5cb926086891c622b3bbe..5a727b27881e5c22b5f75e3daf4b962fefbf967c` (tramo nuevo desde mi última revisión: `077f07a9d1609df03563719b2d54ab97632e2056..5a727b27881e5c22b5f75e3daf4b962fefbf967c`, rutas Android).

**Conclusión:** **nada impide aprobar e integrar la tarea** (`blockers_open: 0`). El bloqueante **R17** y las reservas **H9** y **H11** quedan **CERRADOS** sin introducir regresiones sobre **R14**, **R15** ni sobre la privacidad en dispositivos compartidos. No se han encontrado hallazgos nuevos introducidos por esta tarea; las únicas reservas que permanecen son **preexistentes** y asumibles para tareas posteriores (**H8** aplazado al sprint 6.2 y una observación Baja preexistente, **H12**, sobre cambio de servidor sin sesión activa ante servidores clonados con el mismo `userId`), junto con los límites ya declarados y las pruebas no ejecutadas (dispositivo real y compilación `release`).

---

## Estado de H8, H9, H11 y R17

| ID | Severidad | Estado | Prueba en el código |
|---|---|---|---|
| **R17** | Bloqueante (ronda 1) | **CERRADO** | `SessionStore.cacheGeneration` (`@Volatile`, `private set`) solo cambia en `@Synchronized fun invalidateCache()` y ya no en `clear()` (`SessionStore.kt:120-140`). Se llama antes de vaciar Room en `RecetasViewModel.wipeLocalCaches()` (`RecetasViewModel.kt:247-254`), en `AuthRepository.login()` si `pendingWipe` o cambia el usuario (`Repositories.kt:313-317`), y al cambiar de servidor sin sesión (`RecetasViewModel.kt:364-367, 387-390`). `setLastSyncTime` exige `generation == cacheGeneration && userId != null` (`SessionStore.kt:87-91`). En `SyncRepository`, `applyAcks` usa `acceptsAcks(session)` dentro de la transacción de Room (`Repositories.kt:712-713, 1104-1106`), mientras que envíos, descargas, reintentos y avance de cursor exigen `isCurrent(session)` (`Repositories.kt:709, 777, 790, 1034, 1055, 1076, 1087`). Probado contra Room y `SessionStore` reales en `SessionChangeSyncTest.kt:89-158` (5 casos) y el orden de invalidación en `RecetasViewModelTest.kt:95-123` y `AuthRepositoryUserChangeTest.kt:71-82`. |
| **H9** | Baja (ronda 1) | **CERRADO** | `currentCoroutineContext().ensureActive()` se ejecuta tanto al inicio del `catch (e: Exception)` que sigue a `withContext(NonCancellable)` (`Repositories.kt:1046-1049`) como en el camino de éxito (`Repositories.kt:1086`). Cancelada la corrutina durante `pushSync`, no entra en `recoverFromConflict` ni en `pullOnce` ni convierte la cancelación en reintento aunque `pushSync` falle con `409`, `400` o `IOException`. Verificado en `SyncRepositoryRoomTest.kt:193-221` (éxito) y `SyncRepositoryRoomTest.kt:360-383` (`409`, `400`, `IOException`). |
| **H11** | Baja (ronda 1) | **CERRADO** | Tras un `400`, la segunda subida exige `!secondTry && updated && sessionStore.familyId == familyId && isCurrent(session) && pushRequestFor(readPendingBatch(familyId)) != pushRequest` (`Repositories.kt:1064-1081`). `pushRequestFor` extrae el mapeo sin cambios de contenido y compara el DTO enviado (ignorando cambios locales de `updatedAt`), y `PendingBatch.isEmpty()` conserva exactamente la semántica previa (`Repositories.kt:888-901, 922-1014`, dado que `ingredients` y `steps` solo se consultan si `recipes.first` no está vacía). Verificado en `SyncRepositoryRoomTest.kt:325-358` (petición idéntica, fallo del pull y cambio de familia). |
| **H8** | Baja (preexistente R10, aplazado al sprint 6.2) | **ABIERTO** | `withContext(NonCancellable)` sigue envolviendo `api.pushSync` + `applyAcks` (`Repositories.kt:1040-1043`) y `AuthInterceptor.kt:14-24` / `TokenRefreshAuthenticator.kt:44-56` siguen leyendo `sessionStore` en vivo (fuera de `owned_paths`). La ronda 2 no lo empeora: ante cambio de usuario, `invalidateCache()` + `userId` bloquean tanto `isCurrent` como `acceptsAcks`, y con sesión caducada sin nuevo login no hay tokens para reintentar como otra persona. Aplazado en `HANDOFF.md:29` y `docs/roadmap.md:24` (sprint 6.2). No impide aprobar. |

---

## Hallazgos nuevos y reservas para tareas posteriores

**Introducidos por este cambio (`48f58b8..5a727b2` y tramo `077f07a..5a727b2`):** ninguno.

### H12 — Baja (preexistente, anterior a la tarea · no bloqueante): cambiar de servidor con la sesión caducada no vacía Room si el servidor nuevo comparte `userId`

- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:364-367, 387-390` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:312-317`.
- **Diferencia con lo anterior:** el comportamiento de no vaciar Room al cambiar de servidor con `_isLoggedIn.value == false` ya existía antes de `48f58b8`, al igual que la comprobación únicamente por `lastKnownUserId` en `AuthRepository.login`. Este cambio (`5a727b2`) mejora la situación al añadir `invalidateCache()` en las ramas `else if`, evitando que lleguen ACKs del servidor anterior.
- **Escenario concreto:** la sesión de la persona 1 caduca en el servidor A (`TokenRefreshAuthenticator` llama a `sessionStore.clear()`, dejando Room con datos/pendientes del servidor A, `last_user_id = "user-1"` y `pendingWipe = false`). En `LoginScreen`, cambia la URL al servidor B y entra con una cuenta que tiene el **mismo UUID** `"user-1"` (p. ej., un servidor de pruebas clonado de producción). `saveServerBaseUrl` no vacía Room ni marca `pendingWipe`, y `AuthRepository.login` ve `previousUser == response.user.id`, por lo que los datos y pendientes de Room del servidor A se mezclan con el servidor B y pueden subirse a él. Con dos servidores independientes los UUID difieren y `AuthRepository.login` sí vacía Room; tras cierre explícito, `logout()` ya vació Room.
- **Por qué puede ir a una tarea posterior:** es preexistente, no ocurre en uso familiar normal (un único servidor de producción) ni entre usuarios distintos, y vaciar Room al pulsar «Entrar» con una URL mal escrita borraría ediciones offline del servidor original.
- **Propuesta mínima (opcional para tarea posterior):** guardar en `SessionStore` el origen del último login (`lastKnownServerUrl`) y forzar `invalidateCache()` + `clearLocalData()` en `AuthRepository.login()` cuando cambie el origen, igual que cuando cambia `lastKnownUserId`.

---

## Evaluación del ámbito de diseño y riesgo (rango completo `48f58b8..5a727b2`)

1. **Qué ve la familia si la sesión caduca, se cierra o cambia de cuenta, de servidor o de familia con una subida en vuelo:**
   - *Caduca la sesión sola (`TokenRefreshAuthenticator` -> `sessionStore.clear()`):* la app vuelve a `LoginScreen` (`RecetasViewModel.kt:132-140`), cancela `"sync-pending"` y reinicia `known = emptySet()` (`RecetasViewModel.kt:719-724`), manteniendo Room intacta. Si una subida en vuelo es aceptada por el servidor, `applyAcks` guarda el ACK mediante `acceptsAcks` (`Repositories.kt:712-713, 1106`), reasentando cualquier edición hecha durante la subida sobre la nueva versión base sin mover el cursor ni lanzar `pullOnce` sin sesión (`Repositories.kt:1087`, `SessionStore.kt:89`). Al volver a entrar la misma persona, `uploadPendingWhenOnline` reencola los pendientes al reactivarse `familyIdFlow` y `refresh()` sube la edición posterior sin pérdida (`SessionChangeSyncTest.kt:90-113`).
   - *Cierre explícito de sesión (`logout()` o `deleteAccount()`) y reentrada de la misma cuenta:* `clear()` borra `userId` y cursores, y `wipeLocalCaches()` marca `pendingWipe = true` e incrementa `cacheGeneration` síncronamente antes de lanzar `clearAllTables()` (`RecetasViewModel.kt:247-254`). `login()` espera `wipeJob?.join()` (`RecetasViewModel.kt:215`). Cualquier ACK o descarga anterior queda rechazado por `cacheGeneration`, sin generar borrados fantasma ni adelantar el cursor (`SessionChangeSyncTest.kt:116-127, 144-158`, `SyncRepositoryRoomTest.kt:224-297`).
   - *Cambio de cuenta tras caducidad o cierre:* `AuthRepository.login()` detecta `previousUser != response.user.id` (o `pendingWipe`), llama a `invalidateCache()` y vacía Room antes de guardar la sesión nueva (`Repositories.kt:312-322`, `AuthRepositoryUserChangeTest.kt:71-82`). La persona entrante nunca recibe ACKs ni filas de la anterior (`SessionChangeSyncTest.kt:130-141`).
   - *Cambio de servidor:* con sesión abierta limpia sesión, invalida caché y vacía Room; con sesión caducada invalida caché para descartar ACKs del servidor anterior (`RecetasViewModel.kt:354-390`, `RecetasViewModelTest.kt:110-123`), con el único matiz preexistente anotado en **H12**.
   - *Cambio de familia:* `familyId` se captura al entrar en `pullOnce` y `pushThenPullLocked`; ni los reintentos por `409` ni por `400` se lanzan si la familia activa ya cambió (`Repositories.kt:1055, 1076`, `SyncRepositoryRoomTest.kt:129-140, 348-358`, `SyncRepositoryE2eTest.kt:235-261`). `uploadPendingWhenOnline` programa la subida de la familia nueva si tiene pendientes (`PendingUploadQueueTest.kt:146-157`).

2. **Dispositivos compartidos y privacidad entre familias (incluido aceptar ACK con sesión caducada):**
   - **Seguridad de `acceptsAcks` con `userId == null`:** verificada paso a paso bajo concurrencia real. `applyAcks` corre dentro de una transacción de escritura de Room (`RoomTransactor` / `withTransaction`), que adquiere el bloqueo exclusivo/inmediato de escritura de SQLite igual que `database.clearAllTables()`. Como todo vaciado (`wipeLocalCaches()` y `AuthRepository.login()`) ejecuta `invalidateCache()` (escritura `@Volatile` sobre `cacheGeneration`) **antes** de `clearAllTables()`, solo existen dos órdenes posibles en el bloqueo de SQLite:
     1. `applyAcks` entra antes que `clearAllTables()`: Room aún contiene los datos de la persona saliente (no hay borrados fantasma ni mezcla con la persona nueva), y `clearAllTables()` espera a que termine la transacción y borra íntegramente todo lo escrito antes de que se persista `userId` de la persona entrante.
     2. `clearAllTables()` termina antes de que entre `applyAcks`: la relación *happens-before* de `invalidateCache()` y el bloqueo de SQLite garantiza que `acceptsAcks` lee el `cacheGeneration` incrementado y sale sin escribir nada.
   - Mientras la sesión está caducada (`userId == null`), `applyAcks` solo reconcilia respuestas del `pushSync` de la misma persona sobre su misma base local aún no vaciada (sin mostrar UI autenticada, sin mover el cursor y sin hacer `pullOnce`).
   - Todas las consultas de `PendingSyncDao.observePending` filtran por `familyId` (`Daos.kt:348-356`), y el servidor sigue validando pertenencia en `pull` (`SyncService.java:128-130`) y `requireEditor` con bloqueo de familia en `push` (`SyncService.java:289-292, 605-614`). Sin regresiones de aislamiento entre familias.

3. **Batería y datos con el servidor caído o rechazando siempre:**
   - *Servidor caído (red / `5xx` / `408` / `429`):* `"sync-pending"` exige `NetworkType.CONNECTED`, espera 10 s y realiza 6 intentos (`attempt` 0..5, ~15,5 min) antes de terminar con `Result.success()`; `"family-sync"` hace 1 intento cada 30 min sin reintentos por error salvo `IncompletePullException` (`SyncWorker.kt:47-116`, `SyncWorkerRunnerTest.kt:30-72`, `SyncWorkerTest.kt:26-51`).
   - *Rechazos permanentes:* `401`, `403`, `413` y resto de `4xx` paran en el primer intento de `"sync-pending"`. Ante `400`, `pushThenPullLocked` solo repite una vez si la descarga terminó bien, sigue la misma familia y el DTO resultante cambió (`Repositories.kt:1076-1081`); si el `400` persiste, `"sync-pending"` hace como máximo un reintento en `attempt == 0` y se detiene en `attempt == 1`.
   - *Observación sin bucles:* `known.containsAll(pending)` + `distinctUntilChanged()` impide reprogramar mientras sigan las mismas filas rechazadas, y `enqueuePending` limita la cola a 1 trabajo `RUNNING` + 1 `BLOCKED` (`RecetasViewModel.kt:719-725`, `SyncWorker.kt:47-56`, `PendingUploadQueueTest.kt:102-206`).

4. **Proporcionalidad de la solución:**
   - Muy proporcionada para una app familiar: separa claramente «estado de sesión» (`userId`) de «identidad del contenido de Room» (`cacheGeneration` en memoria, con el mismo ciclo de vida que las subidas en vuelo), sin cambios en servidor ni en el esquema de Room y con pruebas directas contra Room, WorkManager y `SessionStore` reales.

5. **Coherencia de `CONTINUAR.md`, `HANDOFF.md` y `roadmap.md` con el código:**
   - Coherentes entre sí y con el código en `5a727b2`: `CONTINUAR.md:54-70` describe con exactitud la subida al reconectar, los topes de reintento, el descarte tras vaciar Room, el reenvío tras `400`, la conservación de ediciones al caducar la sesión y los residuos (incluido R6); `HANDOFF.md:25-44` coincide con los nombres actuales (`cacheGeneration`, `SessionChangeSyncTest`), el recuento exacto de 279 pruebas, el resultado del emulador y los pendientes (R6, R10/H8, R18); y `docs/roadmap.md:13, 16, 24` ubica correctamente la tarea en sprint 0, R6 en 2.2 y R10/R18 en 6.2.

---

## Validación ejecutada y no ejecutada

- **Ejecutada en esta revisión (Google Antigravity, solo lectura):**
  - Revisión completa de `diff-ronda.patch`, `diff-tarea.patch`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json`, `informe-anterior-antigravity.md` y los 25 archivos completos en `.superpowers/revision-11/fuentes/` (`AppContainer.kt`, `AuthInterceptor.kt`, `AuthRepositoryUserChangeTest.kt`, `CONTINUAR.md`, `Daos.kt`, `Entities.kt`, `FavoriteSyncSequencesTest.kt`, `HANDOFF.md`, `PendingUploadQueueTest.kt`, `RecetasApp.kt`, `RecetasDatabase.kt`, `RecetasViewModel.kt`, `RecetasViewModelTest.kt`, `Repositories.kt`, `roadmap.md`, `SessionChangeSyncTest.kt`, `SessionStore.kt`, `SyncRepositoryE2eTest.kt`, `SyncRepositoryRoomTest.kt`, `SyncRepositoryTest.kt`, `SyncService.java`, `SyncWorker.kt`, `SyncWorkerRunnerTest.kt`, `SyncWorkerTest.kt`, `TokenRefreshAuthenticator.kt`).
  - No se ejecutaron comandos, compilaciones ni pruebas en esta sesión (restricción de solo lectura del encargo).
- **Evidencia aportada por el implementador (`evidencia.json`, `tests.txt`, `scan.txt`, `log.txt`, `HANDOFF.md`):**
  - `gradle testDebugUnitTest --rerun-tasks` sobre `5a727b27881e5c22b5f75e3daf4b962fefbf967c`: salida `0` (`116671 ms`), 279 pruebas confirmadas sumando los 30 suites de `tests.txt`, 0 omitidas, 0 fallos (incluye 5 nuevas en `SessionChangeSyncTest`, 25 en `SyncRepositoryRoomTest`, 28 en `RecetasViewModelTest`, 6 en `AuthRepositoryUserChangeTest`, 39 en `SyncRepositoryTest`, 8 en `SyncRepositoryE2eTest`, 11 en `PendingUploadQueueTest`, 7 en `SyncWorkerRunnerTest`, 3 en `SyncWorkerTest` y 3 en `FavoriteSyncSequencesTest`).
  - Escaneo de seguridad (`scan.txt`): Semgrep 0 hallazgos; TruffleHog 3 falsos positivos conocidos (`https://user:********@example.test`), salida `0`.
  - Comprobación manual en emulador contra la base de pruebas reteniendo 28 s la respuesta de la subida (`HANDOFF.md:38-41`): (1) desmarcar durante la subida + caducidad `401` + reentrada conservó el producto desmarcado en el servidor (observándose además un reintento `POST` de OkHttp con `409` resuelto sin pérdida, dentro de R6); (2) cierre explícito + reentrada con la misma cuenta no borró nada ni envió borrados.
- **No ejecutado / límites declarados:**
  - En `SessionChangeSyncTest`, el cifrado de `EncryptedSharedPreferences` se sustituye por `SharedPreferences` normal por la ausencia de `AndroidKeyStore` en Robolectric (la lógica de `SessionStore` sí corre real).
  - R17 no se reprodujo en el emulador con la versión anterior, solo con prueba automática.
  - Agotamiento de los 5 reintentos probado por partes (`SyncWorkerTest` + `SyncWorkerRunnerTest` + `PendingUploadQueueTest`), no en un único test integrado con `SyncWorker` (R16).
  - No probado en dispositivo real ni en compilación `release` (con R8).
  - Fuera de ámbito: iOS (por decisión del usuario), riesgos ya aceptados H25 y H27, R6 (sprint 2.2), R10/H8 y R18 (sprint 6.2), y los commits del rango ajenos a las rutas de la tarea (arreglo de escritorio y documentación de nivel M).

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
