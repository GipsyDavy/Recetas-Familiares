Commit: 9a4be4f8709d2e05e6e7ed7e64a9868d6f02a465
Evidencia-SHA256: ee92b6232a2d1c220d928a72e2eb69574699ea4a464a829bb6b103f64b49ba5c
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh · Efectivo: Gemini Neon, esfuerzo xhigh]

Revisión de diseño y riesgo (ronda 2, solo lectura) de `fix-2026-12-22-subida-al-reconectar` sobre el rango de la tarea `48f58b835bfa4cf42fc5cb926086891c622b3bbe..9a4be4f8709d2e05e6e7ed7e64a9868d6f02a465` (tramo nuevo desde la ronda 1: `696ec8b16811cca97b5bcf30601087973e52dc8e..9a4be4f8709d2e05e6e7ed7e64a9868d6f02a465`, rutas Android).

---

## Estado de los hallazgos de la ronda 1 (H1–H5)

| ID | Severidad (r1) | Estado | Prueba en el código |
|---|---|---|---|
| **H1** | Alta | **CERRADO** | Descartado al comprobar `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:870-931` (ausente en el paquete de ronda 1): `discardedFavorite` (`SyncService.java:925-931`) devuelve ACK con el `item.id()` enviado, `syncVersion = 1L` y `deleted = true` tanto al unificar con otro favorito existente (`SyncService.java:914-920`) como si la receta no existe o está borrada (`SyncService.java:900-909`). En Android, `reconcileAcks` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:203, 1079-1096`) aplica `ack.deleted` con `syncVersion = 1L`, por lo que `PendingSyncDao.observeAny` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:348`) deja de verlo pendiente. `FavoriteSyncSequencesTest.kt:148-151, 244-251` verifica 0 pendientes en 1536 secuencias y `MAX_RETRIES = 5` (`SyncWorker.kt:74, 85`) aporta además tope de seguridad. |
| **H2** | Media | **CERRADO** | `RecetasViewModel.kt:700-702` no reinicia `pendingSyncJob` si ya está activo (protege rotaciones). `SyncWorker.enqueuePending` (`SyncWorker.kt:46-55`) consulta `"sync-pending"`, no hace nada si hay una subida `RUNNING` y otra `BLOCKED`, usa `APPEND_OR_REPLACE` solo con `RUNNING` y `REPLACE` sobre una `ENQUEUED`. Cubierto contra WorkManager real en `PendingUploadQueueTest.kt:89-142`. |
| **H3** | Media | **PARCIAL** | En `SyncWorkerRunner.runPending` (`SyncWorker.kt:74, 88-90, 106`) el bucle infinito está cortado (`MAX_RETRIES = 5`, y `401`/`403` devuelven `Result.success()` en el primer intento; `SyncWorkerRunnerTest.kt:38-60`), y `Repositories.kt:1026-1034` ya no oculta un `400`/`403` tras un corte de red en `pullOnce` (`SyncRepositoryRoomTest.kt:149-156`). Sin embargo, `runPending` sigue agotando los 6 intentos ante un `400` permanente o `4xx` no recuperables (`404`, `413`, `422`), y al dejarlo en manos del trabajo periódico (`SyncWorkerRunner.run`, `SyncWorker.kt:95-104`), este tampoco filtra `401`/`403`/`4xx` y reintenta 6 veces por ciclo periódico (ver **H6**). |
| **H4** | Media | **CERRADO** | `RecetasViewModel.kt:703-714` observa `(familyId, pending)` y al pasar `familyId` a `null` (cierre de sesión, borrado de cuenta, revocación de sesión o cambio/reseteo de servidor en `RecetasViewModel.kt:228-239, 321-336, 343-387`) llama a `SyncWorker.cancelPending(workManager)` (`SyncWorker.kt:57-59`). Además, `REPLACE` en `enqueuePending` (`SyncWorker.kt:52`) impide heredar esperas de trabajos `ENQUEUED` previos. Probado en `PendingUploadQueueTest.kt:89-98, 158-167` y en emulador (`HANDOFF.md:37-38`). |
| **H5** | Baja | **CERRADO** | `CONTINUAR.md:7431-7432` declara explícitamente que solo se sube lo de la familia activa y que, si se cambia de familia antes de recuperar la red, lo de la otra espera a volver a ella. Además, cambiar de una familia con pendientes a otra que también tiene pendientes ahora programa su subida (`RecetasViewModel.kt:706-712`, `PendingUploadQueueTest.kt:144-156`). *(Sobre la nueva frase de «8 minutos como mucho» añadida en ronda 2, ver **H7**).* |

---

## Hallazgos nuevos

### H6 — Media: `SyncWorkerRunner.run` (trabajo periódico `"family-sync"`) dispara ráfagas de 6 intentos en cada ciclo periódico con el servidor caído durante horas y ante `403`/`400` persistentes

- **Ubicación:**
  - Introducido en ronda 2 (`9a4be4f`): `android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:28-30, 70-74, 95-106` (y `android/app/src/test/java/org/gipsybuho/recetasfamiliares/sync/SyncWorkerRunnerTest.kt:62-67`).
  - En relación con `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1019-1036` (preexistente) y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:88-90`.
- **Qué introduce este cambio frente a lo anterior:**
  - *Anterior (`main` y ronda 1):* `SyncWorkerRunner.run` devolvía `Result.retry()` sin tope; con el servidor caído durante horas el backoff de WorkManager escalaba hasta 5 horas (~10 intentos en 8 h), con el defecto opuesto de poder tardar hasta 5 horas en recuperarse cuando el servidor volvía.
  - *Introducido por `9a4be4f`:* al reutilizar `retryOrLeave(attempt)` con `MAX_RETRIES = 5` en `SyncWorkerRunner.run`, devolver `Result.success()` en el intento 5 reinicia `runAttemptCount = 0` y reprograma el siguiente periodo de 30 min. Además, a diferencia de `runPending` (`SyncWorker.kt:89`), `run` captura cualquier `Exception` sin tratar `401`/`403` ni otros `4xx`.
- **Escenario concreto:**
  1. *Servidor caído durante 8 horas:* en cada periodo de `"family-sync"`, el worker ejecuta **6 intentos** (t=0, +30 s, +1 min, +2 min, +4 min, +8 min = ~15,5 min), devuelve `Result.success()` y en el siguiente ciclo (~30–45 min después según el anclaje del periodo en WorkManager) vuelve a lanzar otra ráfaga de 6 intentos. Con el teléfono despierto o cargando (fuera de Doze profundo), pasa a realizar **entre ~63 y ~96 intentos en 8 horas** (hasta ~190–288 al día), en lugar de 1 intento cada 30 min (16 en 8 h) con la misma recuperación máxima de 30 minutos.
  2. *Cuenta `MEMBER` con cambios locales pendientes (`403`, p. ej. degradada de `ADMIN` mientras estaba sin red, o tras un error capturado en Room en `Repositories.kt:507, 622, 1347, 1378`) o fila con `400` permanente (p. ej. nota sobre receta borrada, `CONTINUAR.md:7398`), incluso con el servidor sano:* `runPending` deja de insistir ante `403` («queda para el trabajo periódico», `SyncWorker.kt:77`), pero `SyncWorkerRunner.run` no filtra `403` ni `400`, de modo que `"family-sync"` ejecuta **6 pares `pushSync` + `pullOnce` en cada ciclo de 30–45 min** (126–192 peticiones HTTP en 8 h, cientos al día) de forma indefinida.
- **Propuesta mínima:**
  1. En `SyncWorkerRunner.run` (`SyncWorker.kt:95-104`):
     - devolver `Result.success()` directamente ante `HttpException` con `401`, `403` y el resto de `4xx` no recuperables (salvo `408`/`429`, y `400` como mucho en `attempt == 0` para permitir limpiar productos de una lista borrada);
     - para el resto de errores transitorios (`IOException`, `5xx`), como el trabajo ya se repite cada 30 min, devolver `Result.success()` sin ráfaga (o como máximo 1 reintento a los 30 s) y reservar `MAX_RETRIES = 5` solo para `IncompletePullException` (donde cada reintento avanza 50 páginas).
  2. Aprovechar en `SyncWorkerRunner.runPending` (`SyncWorker.kt:88-90`) la misma distinción para `4xx` no recuperables (en `400`, reintentar solo en `attempt == 0`; en otros `4xx` distintos de `408`/`429`, devolver `Result.success()` sin consumir 5 reintentos) y cubrir ambos comportamientos en `SyncWorkerRunnerTest.kt`.

---

### H7 — Baja: `CONTINUAR.md` y `HANDOFF.md` expresan el límite de «8 minutos como mucho» sin matizar qué ocurre una vez agotados los 5 reintentos o tras `401`/`403`

- **Ubicación:**
  - Introducido en ronda 2 (`10abcad` / `0b89fae`): `CONTINUAR.md:7427-7428` y `HANDOFF.md:39`.
  - Comportamiento real: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:709-712` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:85, 89, 106`.
- **Qué introduce este cambio frente a lo anterior:** documentación añadida en esta ronda para describir el límite de la cola nueva.
- **Escenario concreto:**
  1. Queda algo pendiente en Room tras agotarse los 5 reintentos de `"sync-pending"` (~15,5 min con el servidor caído o un `400` permanente) o tras un `401`/`403`; `"sync-pending"` termina en `Result.success()` y deja de haber reintentos programados.
  2. Mientras el proceso siga vivo y ese pendiente anterior siga en Room, `PendingSyncDao.observeAny(familyId)` permanece en `true`. Si la persona guarda una edición nueva sin red, `distinctUntilChanged()` (`RecetasViewModel.kt:709`) no vuelve a emitir y `"sync-pending"` no se reprograma.
  3. Al volver la red con la aplicación cerrada, esa nueva edición **no sube en 8 minutos**, sino con el trabajo periódico (hasta **30 minutos**) o al reabrir/actualizar la aplicación. *(Sin pérdida de datos).*
- **Propuesta mínima:**
  - Matizar `CONTINUAR.md:7427-7428` y `HANDOFF.md:39` indicando que el máximo de 8 minutos aplica mientras la tanda de 5 reintentos (~15 min) sigue en curso; una vez agotada (o cortada por `401`/`403`), mientras siga habiendo pendientes en Room con el proceso vivo, lo nuevo espera al trabajo periódico de 30 minutos o a reabrir/actualizar la app. (Y al corregir **H6**, la frase del «ritmo de 30 minutos» en `CONTINUAR.md:7430` pasará a ser exacta).

---

## Evaluación del ámbito de diseño y riesgo

1. **Comprobación de la ventana TOCTOU en `SyncWorker.enqueuePending` (`SyncWorker.kt:46-55`):**
   - **Equiparación verificada y aceptable:** si `REPLACE` cancela una subida recién pasada a `RUNNING` justo entre `first()` y `enqueueUniqueWork`:
     - antes de llegar al servidor: `CancellationException` se propaga (`Repositories.kt:1008`, `SyncWorker.kt:86-87`), libera `syncMutex` y el trabajo nuevo sube todo a los 10 s;
     - tras confirmar en el servidor pero antes de aplicar los ACK: es equivalente a una respuesta perdida. Las altas (`syncVersion == 0L`, `baseSyncVersion == null`) se reenvían con el mismo UUID sin duplicarse y sin resucitar borrados (`SyncService.java:1089`); las ediciones/borrados (`syncVersion < 0L`) reciben `409` y convergen por `recoverFromConflict` al estado ya confirmado en el servidor. Además, en ediciones seguidas sobre una familia que ya tenía pendientes, `distinctUntilChanged()` ni siquiera vuelve a llamar a `enqueuePending`: la ventana solo puede ocurrir tras una transición `false → true`, un cambio de familia con pendientes o una reapertura tras muerte del proceso coincidiendo en el instante exacto de arranque del worker.
     - En la dirección inversa (`RUNNING` que acaba antes de `APPEND_OR_REPLACE`, o presencia de `BLOCKED`): `APPEND_OR_REPLACE` tras `SUCCEEDED` arranca una cadena limpia, y si existe una tarea `BLOCKED`, como la escritura en Room ya se confirmó antes de emitirse `observeAny`, esa tarea `BLOCKED` leerá el cambio al empezar.
2. **Qué ve la familia al recuperar la red:**
   - Lo guardado sin red (compra, recetas, despensa, favoritos y notas) sube automáticamente ~10–13 s después de volver la red, incluso con la app cerrada.
   - Tras un `409`, lo que chocó adopta el estado del servidor (aviso pendiente en tarea aparte) y lo que no chocaba se sube en el segundo intento de la misma sincronización, sin pulsar «Actualizar» dos veces (`Repositories.kt:1011-1018`, `SyncRepositoryRoomTest.kt:94-116`).
3. **Batería y datos con el servidor caído durante horas:**
   - `"sync-pending"` (`runPending`) queda bien acotado a 6 intentos en ~15,5 min y después se detiene.
   - `"family-sync"` (`run`) introduce la regresión descrita en **H6** (ráfagas de 6 intentos cada ciclo de 30–45 min en caídas largas o ante `403`/`400`).
4. **Qué pasa al agotar los 5 reintentos:**
   - `runPending` devuelve `Result.success()` (`SyncWorker.kt:85, 106`), lo cual es acertado: evita tumbar una tarea `BLOCKED` que espere detrás (p. ej. de otra familia), conserva intactas las filas pendientes en Room y deja la subida al trabajo periódico o a la siguiente actualización manual. Solo falta reflejar en la documentación el matiz de nuevas ediciones con el proceso vivo tras terminar la tanda (**H7**).
5. **Cambio de cuenta o de familia con trabajo programado:**
   - Logout, borrado de cuenta, revocación de sesión y cambio/reseteo de servidor ponen `familyIdFlow` a `null` y cancelan `"sync-pending"` (`RecetasViewModel.kt:711`, `PendingUploadQueueTest.kt:158-167`).
   - Cambiar de una familia con pendientes a otra con pendientes programa la subida de la segunda (`RecetasViewModel.kt:706-712`, `PendingUploadQueueTest.kt:144-156`), y devolver `Result.success()` al terminar/cortar por `403` garantiza que una subida en espera detrás no se aborte.
   - En `SyncRepository.pushThenPull` (`Repositories.kt:821-825, 896, 1004, 1016-1017, 1040`), `familyId` y `ownerUserId` se capturan una vez para los dos intentos del `409`, evitando mezclar familias o enviar un lote bajo la sesión de otra persona (`SyncRepositoryRoomTest.kt:119-146`).
6. **Privacidad entre familias:**
   - Sin fugas detectadas. Las seis subconsultas de `PendingSyncDao.observeAny` filtran por `familyId` (`Daos.kt:345-353`), `readPendingBatch` filtra por `familyId`, los dos intentos tras `409` usan el `familyId` capturado y el guard `sessionStore.userId != ownerUserId` antes de `api.pushSync` (`Repositories.kt:1004`), antes de aplicar ACKs (`1040`) y en `pullOnce` (`735`) protege el cambio de usuario en vuelo.
7. **Proporcionalidad de la solución:**
   - Solución muy proporcionada para la app familiar: sin cambios en servidor ni esquema Room, sin acoplar `WorkManager` a los cinco repositorios y con pruebas sólidas sobre Room y WorkManager reales. Corregir **H6** y **H7** son ajustes mínimos sobre este mismo diseño.
8. **Coherencia de `CONTINUAR.md` y `HANDOFF.md`:**
   - Fieles al código en diseño, pruebas, límites de familia activa y muerte del proceso, y descarte de H1; solo desajustados en el ritmo real del periódico ante fallos (**H6**) y el alcance exacto de los 8 minutos (**H7**).

---

## Validación ejecutada y no ejecutada

- **Ejecutada en esta revisión (Google Antigravity, solo lectura):**
  - Inspección completa de `diff-ronda.patch`, `diff-tarea.patch`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json`, `informe-anterior-antigravity.md` y los 19 archivos completos en `.superpowers/revision-8/fuentes/` (`AppContainer.kt`, `CONTINUAR.md`, `Daos.kt`, `Entities.kt`, `FavoriteSyncSequencesTest.kt`, `HANDOFF.md`, `PendingUploadQueueTest.kt`, `RecetasApp.kt`, `RecetasDatabase.kt`, `RecetasViewModel.kt`, `RecetasViewModelTest.kt`, `Repositories.kt`, `SessionStore.kt`, `SyncRepositoryE2eTest.kt`, `SyncRepositoryRoomTest.kt`, `SyncRepositoryTest.kt`, `SyncService.java`, `SyncWorker.kt`, `SyncWorkerRunnerTest.kt`).
  - No se ejecutaron comandos, compilaciones ni pruebas en esta sesión (restricción de solo lectura del encargo).
- **Evidencia aportada por el implementador (`evidencia.json`, `tests.txt`, `scan.txt`, `HANDOFF.md`):**
  - `gradle testDebugUnitTest --rerun-tasks` sobre `9a4be4f8709d2e05e6e7ed7e64a9868d6f02a465`: salida `0` (`103970 ms`), 255 pruebas, 0 omitidas, 0 fallos (incluye 7 pruebas en `PendingUploadQueueTest`, 15 en `SyncRepositoryRoomTest`, 7 en `SyncWorkerRunnerTest` y 3 en `FavoriteSyncSequencesTest`).
  - Escaneo de seguridad (`scan.txt`): Semgrep 0 hallazgos; TruffleHog 3 falsos positivos conocidos (`https://user:********@example.test`), salida `0`.
  - Prueba manual en emulador (`HANDOFF.md:36-38`): con 87 s de espera vieja, un cambio añadido sin red subió con la app cerrada 13 s tras volver la red, y cerrar sesión canceló la subida programada.
- **No ejecutado / lagunas de cobertura:**
  - Faltan pruebas en `SyncWorkerRunnerTest.kt` para `run` ante `401`/`403` y `400` permanente (y ausencia de ráfagas periódicas en caídas prolongadas), así como para `4xx` no recuperables distintos de `401`/`403` en `runPending`.
  - No probado en dispositivo real: servidor caído durante horas, restricciones de batería de fabricantes, muerte del proceso justo al guardar, cuenta `MEMBER` con pendientes en emulador ni compilación `release` con R8.
  - Fuera de ámbito: iOS (por decisión del usuario), riesgos ya aceptados H25 y H27, y los commits fuera de las rutas de esta tarea (`0de2d62` en escritorio y documentación de nivel M).
