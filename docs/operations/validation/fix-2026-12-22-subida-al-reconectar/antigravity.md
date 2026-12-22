Commit: 70a3853c78b780bf2c47cdd3480cb44737e1a74b
Evidencia-SHA256: 0f563cda3106cdf432acf55b6725fedfc4b5d8287c36d0d7dc93bd9cfcabf287
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh · Efectivo: Gemini Neon, esfuerzo xhigh]

Revisión de diseño y riesgo (ronda 3, solo lectura) de `fix-2026-12-22-subida-al-reconectar` sobre el rango de la tarea `48f58b835bfa4cf42fc5cb926086891c622b3bbe..70a3853c78b780bf2c47cdd3480cb44737e1a74b` (tramo nuevo desde la ronda 2: `9a4be4f8709d2e05e6e7ed7e64a9868d6f02a465..70a3853c78b780bf2c47cdd3480cb44737e1a74b`, rutas Android).

**Conclusión de ronda 3:** no queda nada que impida aprobar e integrar la tarea. Los tres hallazgos abiertos de la ronda 2 (**H3**, **H6** y **H7**) están cerrados con código proporcionado y pruebas sobre Room y WorkManager reales. Las tres reservas recogidas abajo (**H8**, **H9** y **H10**) son de severidad **Baja** y pueden ir a tareas posteriores (el origen de **H8** ya está planificado en el sprint 6.2).

---

## Estado de los hallazgos abiertos de la ronda 2 (H3, H6 y H7)

| ID | Severidad (r2) | Estado | Prueba en el código |
|---|---|---|---|
| **H3** | Media (PARCIAL en r2) | **CERRADO** | `SyncWorkerRunner.runPending` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:89-96`) reintenta `400` solo en `attempt == 0`, trata `408` y `429` como transitorios con tope `MAX_RETRIES = 5` (`SyncWorker.kt:75, 93, 116`) y devuelve `Result.success()` en el primer intento para el resto de `4xx` (`401`, `403`, `413`, etc., `SyncWorker.kt:94`). `SyncWorkerRunner.run` (`SyncWorker.kt:103-114`) tampoco reintenta `4xx`. Verificado en `SyncWorkerRunnerTest.kt:30-72` y en `SyncWorkerTest.kt:35-42` sobre el `doWork()` real. |
| **H6** | Media | **CERRADO** | `SyncWorkerRunner.run` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:103-114`) hace un único intento por ciclo periódico de 30 minutos ante errores transitorios y rechazos (`IOException`, `4xx`, `5xx` → `Result.success()`) y reserva `retryOrLeave(attempt)` únicamente para `IncompletePullException`, donde cada reintento avanza 50 páginas. Cubierto en `SyncWorkerRunnerTest.kt:30-44` y `SyncWorkerTest.kt:44-51`. |
| **H7** | Baja | **CERRADO** | Se resuelve la causa raíz y se actualiza la documentación: `PendingSyncDao.observePending` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:341-358`) emite `PendingRow(id, updatedAt)` para las seis tablas editables sin red, y `RecetasViewModel.uploadPendingWhenOnline` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:702-719`) programa una subida cuando aparece cualquier fila no vista (`!known.containsAll(pending)`), incluso tras agotarse los reintentos de otra fila anterior, sin reprogramar cuando la sincronización retira o conserva filas rechazadas. Verificado que todas las escrituras offline de los cinco repositorios fijan `Instant.now().toString()` en `updatedAt`, mientras `mergePulled`, `reconcileAcks` y `settleUnknownToServer` preservan `updatedAt` de las filas pendientes locales. Cubierto en `PendingUploadQueueTest.kt:162-206` y reflejado en `CONTINUAR.md:7427-7435` y `HANDOFF.md:23-24`. |

---

## Hallazgos nuevos (reservas no bloqueantes para tareas posteriores)

### H8 — Baja (no bloqueante · origen preexistente R10, aplazado al sprint 6.2): `withContext(NonCancellable)` impide que `cancelPending` corte una subida ya enviada al cerrar sesión o cambiar de servidor, ampliando ligeramente la ventana de R10 en dispositivos compartidos dentro de la misma familia

- **Ubicación:**
  - Introducido en ronda 3 (`70a3853`): `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1014-1018`.
  - Interacción con código anterior a la tarea (fuera de `owned_paths`): `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/remote/TokenRefreshAuthenticator.kt:44-52`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/remote/AuthInterceptor.kt:14-24`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/core/AppContainer.kt:52-55`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:228-239, 343-389, 716`.
- **Qué introduce este cambio frente a lo anterior:**
  - *Anterior a la tarea (R10):* `AuthInterceptor` y `TokenRefreshAuthenticator` leen `sessionStore` en vivo, y las subidas lanzadas por el trabajo periódico `"family-sync"`, `refresh()` y `syncShoppingSoon()` ya no se cancelaban al cerrar sesión ni al cambiar de servidor.
  - *Introducido por `70a3853`:* al envolver `api.pushSync` + `applyAcks` en `withContext(NonCancellable)`, `SyncWorker.cancelPending(workManager)` (`RecetasViewModel.kt:716`) deja de abortar la llamada OkHttp de `"sync-pending"` si ya había entrado en ese bloque.
- **Escenario concreto:**
  1. En un dispositivo compartido, la persona A (con JWT caducado y cambios offline en `FAMILY_A`) recupera la red; `"sync-pending"` entra en `withContext(NonCancellable)` y envía `POST /api/v1/families/{FAMILY_A}/sync/push`.
  2. La persona A cierra sesión (antes, `cancelPending` abortaba la llamada OkHttp; ahora continúa hasta respuesta o timeout: `connectTimeout = 10 s`, `readTimeout = 30 s`) y la persona B inicia sesión en el mismo dispositivo antes de que llegue el `401`.
  3. Al llegar el `401`, `TokenRefreshAuthenticator.authenticate` (`TokenRefreshAuthenticator.kt:48-52`) observa `sessionStore.accessToken != failedAccessToken` y reintenta el lote de A con el Bearer de B.
  4. **Límite de impacto:**
     - **Entre familias distintas: sin fuga ni escritura cruzada.** El servidor valida `requireEditor(familyId, userId)` sobre el `familyId` de la ruta (`SyncService.java:289, 605-614`) y devuelve `403`, y `Repositories.kt:1017` omite `applyAcks` porque `sessionStore.userId != ownerUserId`.
     - **Dentro de la misma familia:** solo si B es `OWNER`/`ADMIN` de `FAMILY_A`, el servidor aceptaría el lote pendiente de A bajo la identidad y permisos de B (`createdByUserId = userB`).
     - En un cierre de sesión sin login inmediato sobre red colgada, la petición sin cancelar retiene `syncMutex` (`Repositories.kt:825`) hasta agotar el timeout de OkHttp (acotado, no infinito), sin escribir en Room tras la limpieza.
     - Al cambiar de servidor (`saveServerBaseUrl`/`resetServerBaseUrl`), `TokenRefreshAuthenticator.isApiOrigin` (`TokenRefreshAuthenticator.kt:32-34`) bloquea el reintento de `401` si el destino ya cambió de origen; solo subsiste la ventana de microsegundos previa a `DynamicBaseUrlInterceptor` (ya existente en R10).
- **Por qué no impide aprobar:** el riesgo no rompe el aislamiento entre familias, protege contra una pérdida real de datos (R9), la ventana exige cierre de sesión + login de otro `OWNER`/`ADMIN` de la misma familia durante un `401` en vuelo, y la causa raíz (R10) es anterior a la tarea, afecta por igual a `refresh()`, `syncShoppingSoon()` y `"family-sync"`, y está fuera de `owned_paths`.
- **Propuesta mínima (tarea posterior — sprint 6.2):** al abordar R10 en el sprint 6.2, vincular cada petición a las credenciales/usuario con los que se preparó (o comprobar el `ownerUserId` en interceptor y autenticador antes de adjuntar/refrescar el token) para eliminar el problema en todos los caminos de red, incluido el bloque `NonCancellable`.

---

### H9 — Baja (no bloqueante · opcional para tarea posterior): tras salir de `withContext(NonCancellable)` no se comprueba `ensureActive()` antes de `pullOnce` ni ante errores de red

- **Ubicación:**
  - Introducido en ronda 3 (`70a3853`): `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1010-1054`.
- **Qué introduce este cambio frente a lo anterior:** antes de `70a3853`, la cancelación de `api.pushSync` lanzaba `CancellationException` directamente. Con `withContext(NonCancellable)` sobre el mismo dispatcher (`UndispatchedCoroutine`), terminar el bloque no relanza automáticamente `CancellationException` si la corrutina padre fue cancelada mientras corría el bloque.
- **Escenario concreto:**
  1. WorkManager cancela la corrutina durante `withContext(NonCancellable)` (p. ej. por `REPLACE` en la ventana TOCTOU o por `cancelPending`).
  2. Si `api.pushSync` y `applyAcks` terminan bien y el usuario sigue siendo el mismo, el flujo llega a `pullOnce` (`Repositories.kt:1053`) y construye una llamada `api.pullSync` (en producción Retrofit la cancela en `suspendCancellableCoroutine` sin abrir red; en tests con dobles no suspensivos sí llega a ejecutarse, como se aprecia en `SyncRepositoryRoomTest.kt:194`).
  3. Si `api.pushSync` falla con `IOException`/`5xx` mientras la corrutina ya estaba cancelada, `pushThenPullLocked` relanza esa excepción en lugar de `CancellationException` y `SyncWorkerRunner.runPending` devuelve `Result.retry()` (inocuo en WorkManager porque descarta el resultado de un worker ya cancelado).
- **Propuesta mínima (tarea posterior):** añadir `currentCoroutineContext().ensureActive()` justo después del bloque `withContext(NonCancellable)` (antes de continuar hacia `pullOnce`) y comprobar cancelación antes de relanzar un fallo no-HTTP si la corrutina ya fue cancelada.

---

### H10 — Baja (no bloqueante · documentación fuera de las rutas de la tarea): pequeños desajustes de redacción en `docs/roadmap.md` y `CONTINUAR.md`

- **Ubicación:**
  - `docs/roadmap.md:13` (fuera de `owned_paths`): el sprint 0 sigue indicando `ronda 2, PR y fusión` cuando ya está en ronda 3.
  - `CONTINUAR.md:7427-7435` (extracto `fuentes/CONTINUAR.md:57-67`, fuera de `owned_paths`):
    - dice «a los 10 s de haber red» cuando `setInitialDelay(10, TimeUnit.SECONDS)` cuenta desde el guardado (si se editó sin red hace más de 10 s, al reconectar sube de inmediato, como reflejan los 7–8 s del emulador);
    - dice «al cerrar sesión o cambiar de servidor se cancela» seguido de «Una subida ya enviada no se corta hasta guardar la respuesta» (quedaría más preciso especificar «la subida programada se cancela»);
    - al resumir rechazos (`401, 403 y otros 4xx; el 400, a la segunda`) omite el matiz de que `408` y `429` sí se reintentan como errores transitorios (`SyncWorker.kt:93`).
- **Propuesta mínima (en el commit de cierre o próxima actualización documental):** actualizar «ronda 3» en `docs/roadmap.md:13` y precisar esas tres frases en `CONTINUAR.md`.

---

## Evaluación del ámbito de diseño y riesgo

1. **Qué ve la familia al recuperar la red:**
   - Cualquier cambio guardado sin red (compra, recetas, despensa, favoritos y notas) programa su subida y sube automáticamente pocos segundos después de volver la red, incluso con la aplicación en segundo plano o cerrada (verificado en emulador: 7 s tras volver la red, incluso después de un rechazo `413` anterior).
   - Tras un `409`, lo que chocó adopta el estado del servidor y lo pendiente sin conflicto se sube en el segundo intento de la misma sincronización, sin pulsar «Actualizar» dos veces (`Repositories.kt:1022-1030`, `SyncRepositoryRoomTest.kt:96-117`).
   - Si una fila quedó bloqueada tras agotarse los 5 reintentos o por un rechazo (`403`/`413`/`400`), guardar otra cosa o volver a editarla programa inmediatamente su nueva subida sin quedar atascada en el trabajo periódico (`RecetasViewModel.kt:702-719`, `PendingUploadQueueTest.kt:162-194`).
   - Que `applyAcks` corra en `withContext(NonCancellable)` junto a `api.pushSync` evita perder una edición posterior cuando WorkManager sustituye o corta una subida ya aceptada por el servidor (`SyncRepositoryRoomTest.kt:186-212`).
2. **Batería y datos con el servidor caído durante horas o rechazando siempre:**
   - *Servidor caído 8 horas:* `"sync-pending"` hace 6 intentos en ~15,5 minutos (`attempt` 0..5) y se detiene con `Result.success()`; `"family-sync"` hace **1 intento cada 30 minutos** (máximo ~16 en 8 h, menos en Doze). Total ~22 intentos frente a los 63–96 de la ronda 2.
   - *Rechazos permanentes (`401`, `403`, `413`, `422`, etc.):* `"sync-pending"` hace **1 intento** y termina con `Result.success()`; `"family-sync"` hace **1 intento cada 30 minutos** (en `401`, el autenticador limpia la sesión y los ciclos siguientes hacen 0 llamadas). Ante `400`, `"sync-pending"` hace como mucho **2 intentos** (`attempt == 0` reintenta por si el pull limpió productos de una lista borrada; `attempt == 1` termina) y `"family-sync"` 1 por ciclo.
   - *Sin bucle por observación:* al subir o retirar filas no rechazadas, el subconjunto restante sigue contenido en `known` y `observePending` no vuelve a programar `"sync-pending"` (`PendingUploadQueueTest.kt:198-206`).
   - *Matiz menor comprobado:* si `attempt == 0` falla por red (`503`/`IOException`) y `attempt == 1` devuelve `400` por una lista borrada, `pullOnce` limpia los productos de esa lista y el resto queda para el periódico (30 min) o la siguiente edición; sin pérdida de datos ni bucle.
3. **Cierre de sesión o cambio de familia con una subida en vuelo que ya no se cancela:**
   - *Cambio de familia:* `familyId` y `ownerUserId` se capturan al inicio de `pushThenPull` (`Repositories.kt:826-828`). La subida en vuelo termina para su familia original, aplica sus ACKs en las filas de esa familia sin tocar la nueva (`SyncRepositoryRoomTest.kt:119-131`, `SyncRepositoryE2eTest.kt:234-260`) y, si hubo `409`, no lanza la segunda subida porque `sameSession` es `false` (`Repositories.kt:1026-1027`). Si la nueva familia también tiene pendientes, `uploadPendingWhenOnline` encola su subida detrás (`APPEND_OR_REPLACE` si sigue `RUNNING`, `REPLACE` si ya terminó). Al volver después a la familia anterior con pendientes, `known` ya no los contiene y se programa de nuevo su subida automáticamente.
   - *Cierre de sesión / borrado de cuenta / cambio de servidor:* `familyIdFlow` emite `null` y `cancelPending` cancela cualquier subida en espera; la que ya entró en `NonCancellable` termina su llamada HTTP y omite `applyAcks` por el guard `sessionStore.userId == ownerUserId` (`Repositories.kt:1017`). El efecto sobre R10 queda valorado en **H8** (no rompe aislamiento entre familias; origen preexistente en sprint 6.2).
4. **Privacidad entre familias:**
   - Sin regresiones. Las seis ramas de `PendingSyncDao.observePending` filtran por `familyId` (`Daos.kt:348-356`), `readPendingBatch` filtra por `familyId`, los dos intentos de `409` usan el `familyId` capturado, el guard `sessionStore.userId != ownerUserId` protege tanto el envío como la aplicación de ACKs y `pullOnce`, y el backend exige `requireEditor(familyId, userId)` en todo `push` (`SyncService.java:289, 605-614`).
5. **Proporcionalidad de la solución:**
   - Muy proporcionada para una aplicación familiar: sin cambios en servidor ni en esquema de Room, sin acoplar WorkManager a los cinco repositorios, con política de cola simple (máximo 1 en marcha + 1 detrás) y pruebas directas sobre Room, `SyncWorker.doWork()` y WorkManager reales.
6. **Coherencia de `CONTINUAR.md`, `HANDOFF.md` y `roadmap.md` con el código:**
   - `HANDOFF.md` refleja con exactitud el commit `70a3853`, las correcciones, los límites aplazados (R6 en sprint 2.2, R10 en sprint 6.2) y la validación ejecutada y no ejecutada.
   - `CONTINUAR.md` y `docs/roadmap.md` coinciden en lo sustantivo (incluido el ajuste del sprint 6.2 a Android en `1612a30` y el límite R6 en el 2.2), salvo los desajustes menores de redacción anotados en **H10**.

---

## Validación ejecutada y no ejecutada

- **Ejecutada en esta revisión (Google Antigravity, solo lectura):**
  - Inspección completa de `diff-ronda.patch`, `diff-tarea.patch`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json`, `informe-anterior-antigravity.md` y los 23 archivos en `.superpowers/revision-9/fuentes/` (`AppContainer.kt`, `AuthInterceptor.kt`, `CONTINUAR.md`, `Daos.kt`, `Entities.kt`, `FavoriteSyncSequencesTest.kt`, `HANDOFF.md`, `PendingUploadQueueTest.kt`, `RecetasApp.kt`, `RecetasDatabase.kt`, `RecetasViewModel.kt`, `RecetasViewModelTest.kt`, `Repositories.kt`, `roadmap.md`, `SessionStore.kt`, `SyncRepositoryE2eTest.kt`, `SyncRepositoryRoomTest.kt`, `SyncRepositoryTest.kt`, `SyncService.java`, `SyncWorker.kt`, `SyncWorkerRunnerTest.kt`, `SyncWorkerTest.kt`, `TokenRefreshAuthenticator.kt`).
  - No se ejecutaron comandos, compilaciones ni pruebas en esta sesión (restricción de solo lectura del encargo).
- **Evidencia aportada por el implementador (`evidencia.json`, `tests.txt`, `scan.txt`, `HANDOFF.md`):**
  - `gradle testDebugUnitTest --rerun-tasks` sobre `70a3853c78b780bf2c47cdd3480cb44737e1a74b`: salida `0` (`108923 ms`), 263 pruebas, 0 omitidas, 0 fallos (incluye 11 en `PendingUploadQueueTest`, 16 en `SyncRepositoryRoomTest`, 7 en `SyncWorkerRunnerTest`, 3 en `SyncWorkerTest` y 3 en `FavoriteSyncSequencesTest`).
  - Escaneo de seguridad (`scan.txt`): Semgrep 0 hallazgos; TruffleHog 3 falsos positivos conocidos (`https://user:********@example.test`), salida `0`.
  - Prueba manual en emulador contra base de pruebas (`HANDOFF.md:33-34`): tras un `413` en un único intento a «Sal», guardar «Pan» sin red hizo subir los dos 7 s después de recuperar la red con la aplicación en segundo plano.
- **No ejecutado / límites declarados:**
  - En emulador no se logró provocar el corte de una subida ya aceptada por el servidor (cubierto solo por la prueba automática `SyncRepositoryRoomTest.kt:186-212`), ni se probó allí el trabajo periódico con el servidor caído durante horas.
  - No probado en dispositivo real: restricciones de batería de fabricantes, muerte del proceso justo al guardar, cierre de sesión concurrente con una subida en vuelo ni compilación `release` con R8.
  - Fuera de ámbito: iOS (por decisión del usuario), riesgos ya aceptados H25 y H27, R6 (sprint 2.2), R10 (sprint 6.2), y los commits fuera de las rutas de la tarea (`0de2d62` en escritorio y documentación de nivel M).

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
