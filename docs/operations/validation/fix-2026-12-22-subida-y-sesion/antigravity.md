Commit: 077f07a9d1609df03563719b2d54ab97632e2056
Evidencia-SHA256: 2d9c61044ac2792464582b96702b9866491cad27de84e86eb932998ce50afde3
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh · Efectivo: Gemini Neon, esfuerzo xhigh]

Revisión de diseño y riesgo (ronda 1, solo lectura) de `fix-2026-12-22-subida-y-sesion` sobre el rango completo de la tarea `48f58b835bfa4cf42fc5cb926086891c622b3bbe..077f07a9d1609df03563719b2d54ab97632e2056` (tramo nuevo desde mi última revisión: `70a3853c78b780bf2c47cdd3480cb44737e1a74b..077f07a9d1609df03563719b2d54ab97632e2056`, rutas Android).

**Conclusión:** **nada impide aprobar e integrar la tarea** (`blockers_open: 0`). La corrección de **R14** cierra el borrado fantasma tras cerrar sesión y volver a entrar con la misma cuenta; **R15**, **R16** y **H10** quedan cerrados; **H9** queda resuelto en su efecto principal; y tanto el límite declarado de caducidad de sesión en `TokenRefreshAuthenticator` como las reservas Bajas (**H8** aplazado al sprint 6.2, el residuo de **H9** en salidas de error y **H11**) son asumibles y pueden quedar para tareas posteriores.

---

## Estado de H8, H9 y H10 (de la tarea sustituida)

| ID | Severidad | Estado | Prueba en el código y la documentación |
|---|---|---|---|
| **H8** | Baja (origen preexistente R10, aplazado al sprint 6.2) | **ABIERTO** | `withContext(NonCancellable)` sigue envolviendo `api.pushSync` + `applyAcks` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1031-1034`) y `AuthInterceptor.kt:14-24` / `TokenRefreshAuthenticator.kt:44-52` siguen leyendo `sessionStore` en vivo (fuera de `owned_paths`). Queda recogido explícitamente en `HANDOFF.md:28` y `docs/roadmap.md:24` (sprint 6.2). Como mejora colateral de R14, `applyAcks` (`Repositories.kt:1093`) y `pushThenPullLocked` (`Repositories.kt:1025, 1074`) ahora descartan respuestas y descargas si cambió la generación o la persona. No impide aprobar. |
| **H9** | Baja | **PARCIAL** | **Resuelto en el caso principal (y probado):** `currentCoroutineContext().ensureActive()` añadido tras salir de `withContext(NonCancellable)` antes de `pullOnce` (`Repositories.kt:1073`), verificado con `coVerify(exactly = 0) { api.pullSync(...) }` en `SyncRepositoryRoomTest.kt:191-219` (línea `214`). **Pendiente menor (inocuo en producción):** en los caminos de error de `catch (e: HttpException)` (`Repositories.kt:1037-1069`) y excepciones no-HTTP tras `NonCancellable` no se llama a `ensureActive()` antes de entrar en `recoverFromConflict`/`pullOnce` ni antes de relanzar el error; en producción Retrofit cancela `api.pullSync` al instante sin abrir red y WorkManager descarta el resultado de un worker ya cancelado. Puede quedar como reserva Baja no bloqueante. |
| **H10** | Baja (documentación fuera de `owned_paths`) | **CERRADO** | Los cuatro desajustes de redacción quedaron corregidos: `docs/roadmap.md:13` refleja `fix-2026-12-22-subida-y-sesion` y «revisión, PR y fusión»; `CONTINUAR.md:57-59, 64` precisa que la espera de 10 s cuenta «desde que se guarda y a que haya red», que al salir o cambiar de servidor «se cancela la que está programada» y que entre los `4xx` «salvo 408 y 429, que se reintentan; el 400, a la segunda». |

---

## Verificación de R14 (y valoración de los límites declarados)

### Corrección de R14 — **CERRADO**
- **Mecanismo (`SessionStore.kt:87-91, 117-134` y `Repositories.kt:701-708, 736, 745, 751-754, 772, 783-785, 1025, 1043, 1064, 1074, 1091-1093`):**
  - `SessionStore.generation` (`@Volatile`, `private set`) se incrementa en `@Synchronized fun clear()` **después** de borrar `user_id` y el resto de preferencias (conservando `last_user_id` y `pending_wipe`).
  - `SyncRepository.currentSession()` lee `sessionStore.generation` **antes** que `sessionStore.userId`, garantizando en el modelo de memoria de JVM que un inicio de sincronización nunca construye `(usuarioViejo, generaciónNueva)`.
  - `applyAcks` (`Repositories.kt:1091-1093`) y `applyPullPage` (`Repositories.kt:783-785`) comprueban `isCurrent(session)` **dentro de la transacción de Room** (`transactor.run`). Como `database.clearAllTables()` (lanzado por `wipeLocalCaches()` tras `sessionStore.clear()`) también exige el bloqueo de escritura de SQLite y `RecetasViewModel.login()` espera a `wipeJob?.join()` (`RecetasViewModel.kt:215`), o bien la transacción entra después del vaciado y ve `generation` incrementada (descartando el ACK sin invocar `reconcileAcks`), o bien entró antes del vaciado (Room aún conserva las filas, por lo que no hay borrados fantasma) y `clearAllTables()` limpia todo inmediatamente después.
  - `@Synchronized fun setLastSyncTime(familyId, value, generation)` (`SessionStore.kt:87-91`) impide que una descarga de una sesión cerrada mueva el cursor sobre una base recién vaciada; la firma exige `generation` sin valor por defecto, garantizando en compilación que no quedan llamadas antiguas.
  - Cubierto por las cinco pruebas nuevas sobre Room real (`SyncRepositoryRoomTest.kt:222-328`) y reproducido antes y después en emulador con 28 s de retención.
- *Nota técnica sin hallazgo:* fuera de la transacción de Room (p. ej. `Repositories.kt:1025`), una pausa extrema de hilo entre las dos lecturas de `currentSession()` (`generation` y `userId`) que abarcara un ciclo completo de logout + vaciado + login de red de la misma cuenta aún quedaría neutralizada en `applyAcks` (dentro de la transacción) y en `setLastSyncTime`; si en el futuro se toca `SessionStore`, exponer un snapshot `@Synchronized` cerraría incluso esa ventana teórica.

### Valoración del límite en `TokenRefreshAuthenticator` — **ACEPTABLE**
- Cuando `TokenRefreshAuthenticator` llama a `sessionStore.clear()` (`TokenRefreshAuthenticator.kt:36, 55, 69, 74, 81`), incrementa `generation` sin vaciar Room. Si la respuesta de un `pushSync` ya aceptado llega después, `applyAcks` descarta el ACK y la fila queda pendiente con su `syncVersion` anterior.
- Al volver a entrar la misma persona:
  - `RecetasViewModel.init` (`RecetasViewModel.kt:132-138`) ya devolvió la app a `LoginScreen`, así que no puede editar la fila mientras está fuera.
  - Al iniciar sesión, `RecetasViewModel.login()` lanza `refresh()` inmediatamente (`RecetasViewModel.kt:225`): para un alta (`0`) el reenvío sin base es idempotente; para un borrado (`-v, deleted=true`) el `409` confirma el borrado del servidor; y para una edición (`-v`), el `409` trae del servidor la versión ya aceptada con el propio cambio, **sin pérdida de datos** en el caso normal.
  - Solo se perdería una segunda edición hecha sin red sobre la **misma fila** si la red cae justo tras iniciar sesión antes de que `refresh()` sincronice: exactamente el mismo escenario que **R6** (planificado en el sprint 2.2).
- **Decisión:** es un compromiso proporcionado y conservador. Evita ramificar `clear()` en variantes «con/sin vaciado», mantiene la protección del cursor (`clear()` también borra `last_sync_time_*`) y prioriza eliminar el borrado real en el servidor de R14.

### Ausencia de prueba unitaria propia de `SessionStore` — **ACEPTABLE CON INSPECCIÓN MANUAL**
- Revisado `SessionStore.kt` completo línea por línea: `clear()` es el único escritor de `generation` y está `@Synchronized`, igual que `setLastSyncTime`; `generation` es `@Volatile` y se incrementa después de `preferences.edit { clear() ... }`. No se aprecian defectos de concurrencia ni de contrato en esas líneas.

---

## Hallazgos nuevos (reservas no bloqueantes para tareas posteriores)

### H11 — Baja (no bloqueante · introducido en `077f07a`, R15): la segunda subida tras un `400` no comprueba que el `pullOnce` de recuperación haya completado ni que siga activa la misma familia

- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1053-1067`.
- **Qué introduce este cambio frente a lo anterior:** en `70a3853` un `400` solo hacía `pullOnce` y relanzaba; `077f07a` añade una segunda subida en la misma sincronización si `readPendingBatch(familyId) != batch` (`Repositories.kt:1064-1066`).
- **Escenario concreto:**
  1. Un lote falla con `400` (p. ej., producto de una lista borrada por otro miembro) y el `pullOnce` de recuperación falla por red (`IOException`), excepción que `Repositories.kt:1058-1059` añade como suprimida al `400`. Si mientras tanto la pantalla editó otra fila de esa familia, `readPendingBatch(familyId) != batch` resulta verdadero aunque el `pullOnce` no haya retirado la fila rechazada, lanzando una segunda llamada `api.pushSync` innecesaria (acotada a una sola repetición por `secondTry = true`, sin bucle ni pérdida de datos).
  2. De forma menor e inconsistente con el `409` (`Repositories.kt:1043`), si la persona cambió a otra familia durante el `400`, el segundo intento corre igualmente para la familia original (siempre sobre el `familyId` capturado, **sin fuga ni cruce entre familias**), reteniendo `syncMutex` una llamada adicional antes de atender a la familia nueva.
- **Por qué no impide aprobar:** nunca entra en bucle (`secondTry = true`), no pierde datos y no afecta al aislamiento entre familias.
- **Propuesta mínima (opcional para tarea posterior):** registrar si `pullOnce` devolvió `true` (sin error) y exigir `pulled && sessionStore.familyId == familyId` en la condición de `Repositories.kt:1064`.

---

## Evaluación del ámbito de diseño y riesgo (rango completo `48f58b8..077f07a`)

1. **Qué ve la familia al recuperar la red:**
   - Lo guardado sin red en cualquiera de las seis tablas sincronizables (compra, recetas, despensa, favoritos y notas) programa `"sync-pending"` (`Daos.kt:341-358`, `RecetasViewModel.kt:702-719`, `SyncWorker.kt:47-66`) y sube al haber red, incluso con la aplicación en segundo plano o cerrada.
   - Tras un `409` o un `400` provocado por un elemento ya obsoleto (como productos de una lista borrada por otro miembro), la descarga limpia lo conflictivo/sobrante y lo demás se sube en la misma sincronización (`Repositories.kt:1038-1067`, `SyncRepositoryRoomTest.kt:101-123, 298-321`). Si tras un `400` el lote queda vacío, `pushThenPullLocked(..., secondTry = true)` termina con éxito sin esperar un reintento de WorkManager (`Repositories.kt:1006-1010`).
   - Tras agotarse los reintentos de una fila rechazada o bloqueada, cualquier nueva edición o reedición vuelve a programar la subida al instante (`PendingUploadQueueTest.kt:162-232`).
2. **Cerrar sesión, volver a entrar (misma cuenta u otra), cambiar de servidor o de familia con una subida en vuelo:**
   - *Cerrar sesión y volver a entrar con la misma cuenta:* `SessionStore.generation` descarta ACKs, descargas, avance de cursor y reintentos (`409`/`400`) de la sesión anterior (`SyncRepositoryRoomTest.kt:222-295`). Al volver a entrar con Room vacía, la nueva sincronización descarga el estado completo del servidor sin borrar nada.
   - *Cerrar sesión y entrar con otra cuenta:* doble barrera (`userId` y `generation` en `SyncSession`), más `wipeLocalCaches()` al salir y `clearLocalData()` en `AuthRepository.login()` (`Repositories.kt:256-259`) si `previousUser != response.user.id` o `pendingWipe == true`.
   - *Cambiar de servidor (`saveServerBaseUrl` / `resetServerBaseUrl`):* `RecetasViewModel.kt:352-386` llama a `sessionStore.clear()` (incrementa `generation` y pone `_familyId = null`, cancelando la subida programada) y `wipeLocalCaches()`. Esto protege incluso si el nuevo servidor compartiera los mismos UUID de usuario (p. ej. base de pruebas clonada). `TokenRefreshAuthenticator.isApiOrigin` bloquea además reintentos `401` hacia el origen anterior.
   - *Cambiar de familia:* `familyId` se captura al iniciar `pushThenPull` / `pullOnce`; la subida en vuelo termina solo sobre su familia original y su cursor, sin tocar la familia nueva (`SyncRepositoryRoomTest.kt:126-138`, `SyncRepositoryE2eTest.kt:235-261`). `uploadPendingWhenOnline` programa el trabajo de la nueva familia si tiene pendientes (`PendingUploadQueueTest.kt:146-157`).
   - *Límite residual ya acotado:* `withContext(NonCancellable)` mantiene la ventana de R10 (**H8**, sprint 6.2) en dispositivos compartidos si dos `OWNER`/`ADMIN` de la **misma** familia alternan sesión durante un `401` en vuelo.
3. **Dispositivos compartidos y privacidad entre familias:**
   - Sin regresiones. Todas las ramas de `PendingSyncDao.observePending` filtran por `familyId` (`Daos.kt:348-356`), `readPendingBatch` y los reintentos operan con el `familyId` capturado, `applyPullPage` y `applyAcks` validan `SyncSession(userId, generation)` dentro de la transacción de Room, y el servidor sigue exigiendo `requireEditor(familyId, userId)` en cada `push` (`SyncService.java:289, 605-614`) y pertenencia en cada `pull` (`SyncService.java:128-130`).
4. **Batería y datos con el servidor caído o rechazando siempre:**
   - *Servidor caído:* `"sync-pending"` hace 6 intentos (`attempt` 0..5, ~15,5 min) y termina con `Result.success()`; `"family-sync"` hace 1 intento cada 30 min sin reintentar fallos de red/5xx (`SyncWorker.kt:75, 81-116`, `SyncWorkerRunnerTest.kt:30-72`, `SyncWorkerTest.kt:26-51`).
   - *Rechazos permanentes (`401`, `403`, `413`, etc.):* `"sync-pending"` hace 1 intento y devuelve `Result.success()`; ante `400` hace como mucho 1 intento adicional en `attempt == 0` (por si el `pullOnce` falló por red) y termina en `attempt == 1`; `408` y `429` respetan el tope `MAX_RETRIES = 5`.
   - *Sin bucle por observación:* al subir o mantener filas ya vistas, `known.containsAll(pending)` evita reprogramar (`PendingUploadQueueTest.kt:197-206`).
5. **Proporcionalidad de la solución:**
   - Muy proporcionada para una aplicación familiar: un contador entero `@Volatile` en `SessionStore` más `SyncSession(userId, generation)` en `SyncRepository`, sin tocar el servidor ni el esquema de Room y con pruebas directas sobre Room y WorkManager reales.
6. **Coherencia de `CONTINUAR.md`, `HANDOFF.md` y `roadmap.md` con el código:**
   - Los tres documentos son coherentes entre sí y con el código en `077f07a`: describen con exactitud la subida automática, los topes de reintento, `SessionStore.generation`, el reenvío tras `400`, la garantía de `NonCancellable` con `ensureActive()`, los límites declarados (caducidad de sesión en `TokenRefreshAuthenticator`, R6 en sprint 2.2, R10/H8 en sprint 6.2) y lo probado y no probado.

---

## Validación ejecutada y no ejecutada

- **Ejecutada en esta revisión (Google Antigravity, solo lectura):**
  - Revisión completa de `diff-ronda.patch`, `diff-tarea.patch`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json`, `informe-anterior-antigravity.md` y los 23 archivos completos en `.superpowers/revision-10/fuentes/` (`AppContainer.kt`, `AuthInterceptor.kt`, `CONTINUAR.md`, `Daos.kt`, `Entities.kt`, `FavoriteSyncSequencesTest.kt`, `HANDOFF.md`, `PendingUploadQueueTest.kt`, `RecetasApp.kt`, `RecetasDatabase.kt`, `RecetasViewModel.kt`, `RecetasViewModelTest.kt`, `Repositories.kt`, `roadmap.md`, `SessionStore.kt`, `SyncRepositoryE2eTest.kt`, `SyncRepositoryRoomTest.kt`, `SyncRepositoryTest.kt`, `SyncService.java`, `SyncWorker.kt`, `SyncWorkerRunnerTest.kt`, `SyncWorkerTest.kt`, `TokenRefreshAuthenticator.kt`).
  - No se ejecutaron comandos, compilaciones ni pruebas en esta sesión (restricción de solo lectura del encargo).
- **Evidencia aportada por el implementador (`evidencia.json`, `tests.txt`, `scan.txt`, `HANDOFF.md`):**
  - `gradle testDebugUnitTest --rerun-tasks` sobre `077f07a9d1609df03563719b2d54ab97632e2056`: salida `0` (`109860 ms`), 268 pruebas, 0 omitidas, 0 fallos (incluye 21 en `SyncRepositoryRoomTest`, 39 en `SyncRepositoryTest`, 8 en `SyncRepositoryE2eTest`, 11 en `PendingUploadQueueTest`, 7 en `SyncWorkerRunnerTest`, 3 en `SyncWorkerTest`, 26 en `RecetasViewModelTest` y 3 en `FavoriteSyncSequencesTest`).
  - Escaneo de seguridad (`scan.txt`): Semgrep 0 hallazgos; TruffleHog 3 falsos positivos conocidos (`https://user:********@example.test`), salida `0`.
  - Prueba manual en emulador contra la base de pruebas reteniendo 28 s la respuesta de la subida (`HANDOFF.md:32-34`): con la versión anterior el producto se borró del servidor al cerrar sesión y volver a entrar con la misma cuenta; con `077f07a` se conservó en el servidor y en la aplicación, sin enviar ningún borrado.
- **No ejecutado / límites declarados:**
  - `SessionStore` no tiene prueba unitaria propia (usa `EncryptedSharedPreferences`, no admitido por Robolectric en este proyecto; las pruebas simulan su contrato y su código se verificó por inspección manual).
  - No probado en dispositivo real, compilación `release` (con R8) ni corte de una subida en el emulador (cubierto por prueba automática `SyncRepositoryRoomTest.kt:191-219`).
  - Fuera de ámbito: iOS (por decisión del usuario), riesgos aceptados H25 y H27, R6 (sprint 2.2), R10/H8 (sprint 6.2), y los commits del rango ajenos a las rutas de la tarea (`0de2d62` en escritorio y documentación de nivel M).

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
