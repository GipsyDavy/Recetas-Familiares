Commit: 696ec8b16811cca97b5bcf30601087973e52dc8e
Evidencia-SHA256: b6cb55ee15ed567771f2224dc2b6088753e5388dc07e48ef40dd89fd3fe97f63
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh · Efectivo: Gemini Neon, esfuerzo xhigh]

Revisión de diseño y riesgo (ronda 1, solo lectura) de `fix-2026-12-22-subida-al-reconectar` sobre el rango `48f58b835bfa4cf42fc5cb926086891c622b3bbe..696ec8b16811cca97b5bcf30601087973e52dc8e` (rutas Android de la tarea).

---

## Hallazgos

### H1 — Alta: Favorito creado sin red que el servidor unifica bajo otro ID o descarta mete a `sync-pending` en un bucle infinito de `pushSync` + `pullSync`

- **Ubicación:**
  - Introducido/activado por este cambio: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:48-53` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:348`.
  - Causa raíz preexistente (amplificada aquí): `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1072-1086` (en relación con `Repositories.kt:1337-1347`).
- **Qué introduce este cambio frente a lo anterior:**
  - *Anterior:* al marcar un favorito sin red, `FavoriteRepository.toggle` (`Repositories.kt:1337-1347`) crea siempre una fila local nueva con UUID propio y `syncVersion = 0L`. Si el servidor ya tenía otro favorito para esa receta (activo o desmarcado antes), responde en el ACK con el ID del servidor (`Repositories.kt:1075-1076`, `CONTINUAR.md:7384,7389`); si la receta fue borrada por otro miembro, el servidor descarta el favorito sin devolver ACK (`CONTINUAR.md:7384,7391`). En `Repositories.kt:1072-1086`, `upsertAll` guarda el ID del servidor pero **nunca elimina de Room la fila local con `syncVersion = 0L`** (a diferencia de `forgetDeletesUnknownToServer` en `Repositories.kt:1066-1071` para listas y productos). Antes esto solo provocaba reenvíos en el trabajo periódico de 30 minutos. *(Nota: esto es distinto de H25 —que trata de desmarcar un favorito justo durante la subida—; aquí basta con marcar favorito sin red sin concurrencia en el envío).*
  - *Introducido por este cambio:* `PendingSyncDao.observeAny` (`Daos.kt:348`) detecta esa fila huérfana (`syncVersion = 0L <= 0`) como pendiente y `SyncWorkerRunner.runPending` (`SyncWorker.kt:53`) devuelve `Result.retry()` sin tope siempre que `hasPending()` siga en `true` tras un `pushThenPull()` exitoso.
- **Escenario concreto:**
  1. Una receta que antes estuvo marcada y desmarcada como favorita (el servidor conserva su fila borrada con ID `f-srv`) se vuelve a marcar como favorita sin red en Android → Room guarda `f-local` (`syncVersion = 0L`). *(Alternativa: se marca sin red una receta que otro miembro borró en el servidor).*
  2. Al volver la red, `sync-pending` ejecuta `pushThenPull()`: `pushSync` responde 200 con `f-srv` (o sin ACK si la receta se borró) y `pullOnce()` termina bien. `f-local` permanece en `favorite_recipes` con `syncVersion = 0L`.
  3. `SyncWorker.kt:53` comprueba `hasPending()` → `true` → devuelve `Result.retry()`.
  4. WorkManager entra en reintentos perpetuos (30 s, 1 min, 2 min, ..., cada 5 h para siempre, y de nuevo en cada arranque), ejecutando `pushSync` + `pullSync` en bucle sin que la condición pueda desaparecer (en el caso de receta borrada ni siquiera existe pantalla para quitar el favorito). Además, mientras `f-local` siga reenviándose, si otro miembro desmarca esa receta, el reenvío perpetuo la vuelve a marcar.
- **Propuesta mínima:**
  1. En `SyncRepository.pushThenPullLocked` (`Repositories.kt:1072-1086`), dentro de la misma transacción de los ACK, borrar de `favorite_recipes` las filas enviadas de `pendingFavorites` con `syncVersion == 0L` cuyo `id` no esté en los ACK recibidos (verificando que no cambiaron en Room mientras subían), de forma análoga a `forgetDeletesUnknownToServer`.
  2. Como red de seguridad en `SyncWorkerRunner.runPending` (`SyncWorker.kt:48-53`), acotar los reintentos consecutivos cuando `pushThenPull()` termina sin error pero `hasPending()` sigue en `true` (p. ej. pasar `runAttemptCount` y devolver `Result.failure()` tras 2–3 intentos fallidos por esa causa, dejándolo al trabajo periódico).

---

### H2 — Media: `ExistingWorkPolicy.APPEND_OR_REPLACE` encadena trabajos `SyncWorker` sin límite en el uso normal con red de la compra y al rotar/reabrir sin red

- **Ubicación:**
  - Introducido por este cambio: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:696-719` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:32-42`.
  - En interacción con `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:125-128` y `RecetasViewModel.kt:805-830` (preexistentes).
- **Qué introduce este cambio frente a lo anterior:** completamente nuevo en esta tarea.
- **Escenario concreto:**
  1. *Uso cotidiano con red en la lista de la compra:* `ShoppingListRepository` escribe primero en Room (`syncVersion <= 0`) y `syncShoppingSoon()` (`RecetasViewModel.kt:819-830`) sube el cambio en ~200 ms (`syncVersion > 0`). Cada producto añadido, editado o marcado con el checkbox genera un pulso `false → true → false` en `PendingSyncDao.observeAny(familyId)`. Como `SyncWorker.pendingRequest()` (`SyncWorker.kt:38-42`) fija `PENDING_DELAY_SECONDS = 10L`, el trabajo `"sync-pending"` anterior sigue en estado `ENQUEUED` cuando llega el siguiente pulso 2–5 s después. `ExistingWorkPolicy.APPEND_OR_REPLACE` **encadena** un nuevo trabajo detrás del existente siempre que esté `ENQUEUED`, `RUNNING` o `BLOCKED`. Marcar 20 productos en el supermercado con red genera una cadena de hasta ~20 `SyncWorker` en serie que van despertando WorkManager y Room cada ~10 s durante más de 3 minutos aunque ya no haya nada que subir (el propio test `RecetasViewModelTest.kt:122-126` reproduce el reencolado en cada pulso `false → true`).
  2. *Sin red o con el servidor caído:* `RecetasApp.kt:125-128` llama a `viewModel.scheduleSync(workManager)` en cada recreación de la Activity (rotación de pantalla, cambio de modo oscuro/claro) o reinicio de proceso. `RecetasViewModel.kt:699-700` cancela `pendingSyncJob` y lanza un flujo nuevo cuyo `distinctUntilChanged()` parte vacío: si hay pendientes, emite `true` otra vez y añade otro nodo `BLOCKED` a la cadena de `"sync-pending"`. Lo mismo ocurre cada vez que se alterna de familia A (con pendientes) a B (sin pendientes) y de vuelta a A.
- **Propuesta mínima:**
  1. En `uploadPendingWhenOnline` (`RecetasViewModel.kt:699`), no cancelar ni reiniciar `pendingSyncJob` si ya está activo (`if (pendingSyncJob?.isActive == true) return`).
  2. Antes de llamar a `enqueueUniqueWork("sync-pending", ExistingWorkPolicy.APPEND_OR_REPLACE, ...)` (`RecetasViewModel.kt:711`), comprobar si la cola `"sync-pending"` ya tiene algún trabajo en estado `ENQUEUED` o `BLOCKED`: si ya existe uno en espera (aún no ha leído Room, y la escritura ya está confirmada en SQLite antes de que `observeAny` emita `true`), no hace falta encolar otro. Así se conserva el cierre de la carrera cuando hay un trabajo `RUNNING`, se respeta el backoff si el servidor está caído y la cadena queda acotada a como máximo 1 trabajo en espera.

---

### H3 — Media: Errores `400` permanentes y otros `4xx` no recuperables reintentan indefinidamente en `SyncWorkerRunner.runPending`

- **Ubicación:**
  - Introducido por este cambio: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:56-57` (y `SyncWorker.kt:38-42` por backoff implícito).
  - En interacción con `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:507, 621, 1011-1018, 1368` (preexistentes).
- **Qué introduce este cambio frente a lo anterior:**
  - *Anterior:* `Repositories.kt:507, 621, 1368` capturan cualquier `Exception` (también un `HttpException(400)`) al guardar recetas, stock o notas y lo encolan en Room con `syncVersion = 0L` sin validación previa de límites, y editar sin red una nota ligada a una receta borrada por otro sigue dando `400` (`CONTINUAR.md:7398`).
  - *Introducido por este cambio:* `SyncWorkerRunner.runPending` (`SyncWorker.kt:56-57`) devuelve `Result.retry()` para todo `HttpException` distinto de `401` y `403`, sin límite de intentos.
- **Escenario concreto:**
  1. Queda en Room una fila que el servidor rechaza siempre con `400` (p. ej. nota editada sin red sobre receta borrada, o receta/stock/nota que incumple un límite del servidor) o el servidor responde `404`/`413`/`422`.
  2. En el intento 0 de un `400`, `Repositories.kt:1016` ya ejecuta `pullOnce` (lo que resuelve en 1 reintento el caso recuperable de productos de una lista borrada). Si el `400` es permanente, el intento 1 vuelve a fallar con `400`, vuelve a ejecutar `pullOnce` y devuelve `Result.retry()` **sin tope**: WorkManager repite `pushSync` + `pullSync` en backoff exponencial hasta cada 5 horas indefinidamente (consumiendo datos y batería sin posibilidad de éxito).
- **Propuesta mínima:**
  - Pasar `runAttemptCount` a `SyncWorkerRunner.runPending`:
    - ante `400`: devolver `Result.retry()` solo en el primer intento (`runAttemptCount == 0`) y `Result.failure()` a partir del siguiente;
    - ante el resto de `4xx` (`in 400..499`) salvo `408` y `429`: devolver `Result.failure()` directamente;
    - mantener `Result.retry()` para `408`, `429`, `5xx` y errores de red (`IOException`).
  - Declarar explícitamente `.setBackoffCriteria(BackoffPolicy.EXPONENTIAL, ...)` en `SyncWorker.pendingRequest()` (`SyncWorker.kt:38-42`) para que la política de espera quede explícita y verificable en test.

---

### H4 — Media: Cerrar sesión o cambiar la URL del servidor no cancela `"sync-pending"` y puede dejar a la siguiente cuenta bloqueada tras el backoff de la anterior

- **Ubicación:**
  - Introducido por este cambio / integración faltante: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:125-134` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:228-239, 343-387, 696-716`.
- **Qué introduce este cambio frente a lo anterior:** `"sync-pending"` y `pendingSyncJob` son nuevos en esta tarea; el ciclo de cierre de sesión y cambio de servidor no los cancela.
- **Escenario concreto:**
  1. Con la cuenta A iniciada, el servidor permanece caído varias horas (o devuelve un error reintentable), dejando `"sync-pending"` en estado `ENQUEUED` con un backoff acumulado de 2–5 horas.
  2. La cuenta A cierra sesión (`logout()`, `RecetasViewModel.kt:228`) o cambia la URL del servidor (`saveServerBaseUrl()` / `resetServerBaseUrl()`, `RecetasViewModel.kt:343-387`). `RecetasApp.kt:132-133` solo llama a `stopChatBadge()`; `"sync-pending"` sigue en WorkManager y `pendingSyncJob` sigue vivo.
  3. Inicia sesión la cuenta B (en el mismo dispositivo compartido o contra otro servidor) y guarda cambios sin red. `uploadPendingWhenOnline` encola el trabajo de la cuenta B con `APPEND_OR_REPLACE`, que queda **`BLOCKED` detrás de la espera de horas del trabajo de la cuenta A**. Al recuperar la red con la app cerrada, los cambios de B no suben a los 10 s sino cuando venza el backoff heredado (o llegue el periódico de 30 min).
  4. *(Privacidad verificada: no hay fuga de datos entre cuentas porque `logout()` limpia `SessionStore` y ejecuta `wipeLocalCaches()` con `pendingWipe` fail-closed en el siguiente login, y sin sesión `hasPending()` devuelve `false` sin llamar a la API).*
- **Propuesta mínima:**
  - Cancelar `pendingSyncJob` en `logout()`, `saveServerBaseUrl()` y `resetServerBaseUrl()` (p. ej. al limpiar la sesión) y cancelar `"sync-pending"` en la rama `else` de `LaunchedEffect(isLoggedIn)` en `RecetasApp.kt:132-133` (`WorkManager.getInstance(context).cancelUniqueWork("sync-pending")`).

---

### H5 — Baja: Cambio de familia antes de recuperar la red y precisión de `CONTINUAR.md` / `HANDOFF.md`

- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:824-827`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:27, 38-42`, `CONTINUAR.md:7424-7425` y `HANDOFF.md:19-24`.
- **Qué introduce este cambio frente a lo anterior:** `SyncRepository` ya sincronizaba únicamente `sessionStore.familyId` (preexistente). El trabajo nuevo `"sync-pending"` tampoco guarda `familyId` en `inputData` y actúa sobre la familia activa en el momento de ejecutarse.
- **Escenario concreto:**
  1. Una persona perteneciente a dos familias (A y B) añade productos sin red en A → se encola `"sync-pending"`.
  2. Antes de recuperar la red cambia a B (`switchActiveFamily` funciona offline usando `_families.value` en memoria).
  3. Al volver la red, `"sync-pending"` evalúa `hasPending()` sobre B (`false`) y termina en `Result.success()`. Los cambios de A permanecen en Room sin subir hasta que la persona vuelva a activar la familia A (entonces `switchActiveFamily` lanza `refresh()` y `observeAny(A)` reencola `"sync-pending"`).
  4. `CONTINUAR.md:7424-7425` indica: *«Al abrir la aplicación el trabajo se programa solo para la familia activa, igual que la sincronización»*. La redacción resulta algo estrecha porque el mismo límite aplica al cambiar de familia con la app abierta antes de reconectar (y `HANDOFF.md` no menciona esta limitación).
- **Propuesta mínima:**
  - Si se acepta mantener la sincronización acotada a la familia activa (decisión proporcionada y coherente con `SyncRepository`), matizar `CONTINUAR.md:7424-7425` para reflejar que también ocurre si se cambia de familia antes de volver la red, y dejarlo recogido si se actualiza `HANDOFF.md`.

---

## Evaluación completa del ámbito de diseño y riesgo

1. **Qué ve la familia al recuperar la red y cuando dos personas cambian lo mismo:**
   - En el flujo feliz (sin cambios simultáneos), lo guardado sin red en compra, recetas, despensa, favoritos y notas se sube automáticamente al volver la red, incluso con la aplicación cerrada (~10 s de espera inicial desde el guardado).
   - Cuando dos personas cambian lo mismo (409): `SyncRepository.pushThenPullLocked` (`Repositories.kt:1003-1010`) resuelve el conflicto con `recoverFromConflict` (gana el servidor en lo que chocó, silenciosamente —aviso aplazado en tarea aparte según `HANDOFF.md:31`—) y repite la subida **una sola vez** si siguen la misma familia y la misma persona, evitando que los cambios que no chocaban esperen 30 minutos. Si ocurre un segundo 409 seguido, corta sin entrar en bucle ni repetir la descarga (`Repositories.kt:983, 1006`), y en `"sync-pending"` `runPending` devuelve `Result.retry()` para resolverlo después. Diseño correcto en el núcleo del 409.
2. **Consumo de batería y de datos:**
   - Con el servidor caído durante horas (5xx o error de red), el backoff exponencial por defecto de WorkManager (30 s hasta tope de 5 h) limita las peticiones a ~10 en 8 horas, lo cual es razonable.
   - Sin embargo, presentan riesgo real de desperdicio de batería/datos los hallazgos **H1** (bucle infinito de `pushSync`+`pullSync` por favoritos huérfanos), **H2** (encadenado ilimitado de `SyncWorker` por `APPEND_OR_REPLACE` en uso normal de compra y rotaciones) y **H3** (reintentos infinitos en `400` permanente y `4xx` no recuperables).
3. **Cambio de cuenta o de familia con trabajo programado:**
   - Cambio de sesión/familia durante un 409: bien protegido por `val sameSession = sessionStore.familyId == familyId && sessionStore.userId == ownerUserId` (`Repositories.kt:1008`) y por el guard `sessionStore.userId != ownerUserId` en `pullOnce` y antes de aplicar ACK (`Repositories.kt:732, 1020`).
   - Pendiente: cancelar `"sync-pending"` al cerrar sesión o cambiar de servidor (**H4**) y documentar el matiz de cambio de familia antes de reconectar (**H5**).
4. **Privacidad entre familias:**
   - Sin fugas detectadas. Todas las subconsultas de `PendingSyncDao.observeAny(familyId)` (`Daos.kt:345-353`) filtran por `familyId` (y `shopping_list_items` filtra por `shoppingListId IN (SELECT id FROM shopping_lists WHERE familyId = :familyId AND deleted = 0)`), `readPendingBatch` filtra por `familyId`, y el reintento tras 409 comprueba `sameSession` antes de volver a subir.
5. **Quien no tiene permiso de edición (`MEMBER`):**
   - La UI de compra oculta la escritura a `MEMBER` (`RecetasApp.kt:750`). Si una cuenta pasa a `MEMBER` con cambios locales previos o recibe un `403` en `pushSync`, `Repositories.kt:1011-1017` descarga igualmente los cambios ajenos (avanzando el cursor) y `SyncWorkerRunner.runPending` devuelve `Result.failure()` (`SyncWorker.kt:57`) para no gastar batería reintentando en bucle.
   - Comportamiento residual aceptable pero digno de tener presente (coherente con `CONTINUAR.md:7424`): los cambios rechazados con `403` que nadie más tocó siguen en Room con `syncVersion <= 0`, por lo que al reabrir la app `uploadPendingWhenOnline` vuelve a encolar un único intento de `"sync-pending"` (porque `APPEND_OR_REPLACE` sustituye `FAILED`), y el trabajo periódico `"family-sync"` (preexistente) sigue aplicando `Result.retry()`. Tampoco se avisa en pantalla cuando el `403` llega en segundo plano o en `refresh()`.
6. **Proporcionalidad de la solución:**
   - La arquitectura elegida (reutilizar `SyncWorker` con `ONLY_PENDING`, una consulta `EXISTS` en `PendingSyncDao` sin cambio de esquema de Room, y un único reintento tras 409 en `pushThenPullLocked`) es **proporcionada y limpia** para el tamaño de la app.
   - Alternativa considerada: encolar `"sync-pending"` directamente en los puntos de escritura offline de cada repositorio eliminaría los pulsos online de la compra y la ventana de muerte del proceso justo tras guardar, pero obligaría a inyectar un planificador en cinco repositorios y seguiría necesitando `hasPending()` en el worker y la gestión de filas heredadas. Corregir **H1–H4** sobre el diseño actual mantiene la sencillez sin añadir complejidad innecesaria.
7. **Coherencia de `CONTINUAR.md` y `HANDOFF.md` con el código:**
   - En general describen fielmente el diseño, las pruebas ejecutadas, el alcance sin cambios de servidor ni esquema y que la tarea sigue pendiente de revisión. Única imprecisión menor: el matiz de cambio de familia antes de reconectar en `CONTINUAR.md:7424-7425` (**H5**).

---

## Validación ejecutada y no ejecutada

- **Ejecutada por esta revisión (Google Antigravity, solo lectura):**
  - Revisión estática completa de `diff-tarea.patch`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json` y los 16 archivos fuente completos facilitados en `.superpowers/revision-7/fuentes/` (`Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `RecetasApp.kt`, `AppContainer.kt`, `SessionStore.kt`, `SyncRepositoryRoomTest.kt`, `SyncRepositoryTest.kt`, `SyncRepositoryE2eTest.kt`, `SyncWorkerRunnerTest.kt`, `RecetasViewModelTest.kt`, `CONTINUAR.md`, `HANDOFF.md`).
  - No se ejecutaron comandos, compilaciones ni pruebas en esta sesión (restricción de solo lectura del encargo).
- **Evidencia aportada por el implementador (`evidencia.json`, `tests.txt`, `scan.txt`):**
  - `gradle testDebugUnitTest --rerun-tasks` sobre `696ec8b16811cca97b5bcf30601087973e52dc8e`: salida `0` (`107706 ms`).
  - `assembleDebug`: salida `0`; pruebas manuales en emulador de subida con app cerrada (8 s) y conflicto 409 (3 s).
  - Escaneo de seguridad (`scan.txt`): Semgrep 0 hallazgos; TruffleHog 3 hallazgos no verificados, todos falsos positivos conocidos (`https://user:********@example.test`), salida `0`.
- **No ejecutado / lagunas de cobertura:**
  - Declaradas en `tests.txt`: varios días sin red, restricciones de batería de fabricantes, muerte del proceso justo tras guardar, cuenta `MEMBER` en emulador y compilación `release` con R8; `se sabe si queda algo sin subir de la familia` no se comprobó en rojo antes de implementar.
  - Faltan pruebas automatizadas para los casos de los hallazgos: favorito offline unificado bajo otro ID o descartado por receta borrada (**H1**), múltiples escrituras consecutivas en compra / rotaciones sin encadenar trabajos (**H2**), límite de reintentos ante `400` permanente y `4xx` (**H3**), y cancelación de `"sync-pending"` al cerrar sesión o cambiar de servidor (**H4**).
  - Backend e iOS no inspeccionados ni ejecutados (fuera de ámbito de esta tarea Android).
