Commit: f1d659a442abc43535c22572d69f7dff70b7fc44
Evidencia-SHA256: d4972f7c09a7461a39e9a7c87e251eb5482528e4d61bd634413f6b09de261ea3
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión de diseño y riesgo (ronda 2 de 3) de `fix-2026-12-23-cambios-perdidos-sync` (`aea0fb2a..f1d659a4`, solo Android, Room 4 → 5). Revisión en modo solo lectura sobre los archivos preparados en `.superpowers/revision-20/`.

## Estado de los hallazgos de la ronda 1

| ID | Severidad R1 | Estado en `f1d659a` | Comprobación en código y pruebas |
|---|---|---|---|
| **H50** | Alta | **Resuelto** | `RecetasViewModel.kt:780-784, 998-1006, 1034-1042, 1060-1068` llaman ahora a `syncSoon(FORBIDDEN_FAVORITE)` y `syncSoon(FORBIDDEN_DELETE)` (`:102-104`), eliminando el retardo de 10 s de `SyncWorker` con red y explicando el 403. Cubierto en `RecetasViewModelTest.kt:319-344`. |
| **H51 / R52** | Alta | **Resuelto parcialmente (residuo en H60)** | `StockRepository.update` (`Repositories.kt:697-720`) y `FamilyNoteRepository.update` (`:1563-1581`) apuntan en `sent_changes` cuando el `PUT` REST falla sin rechazo 4xx (`!e.isRejection()`). Cubre el caso ordinario con Room al día (`ConcurrentEditSyncTest.kt:325-359`), pero queda un hueco cuando Room ya iba atrasado respecto al servidor o tras dos respuestas perdidas seguidas (ver **H60**). |
| **H52 / R51** | Media / Alta | **Resuelto** | `SentChangeEntity` (`Entities.kt:155-156`), `MIGRATION_4_5` (`AppContainer.kt:129-133`) y `5.json:761-797` incluyen `resultVersion` en la clave primaria. `sentFromHere` (`Repositories.kt:904-907`) exige `it.resultVersion == row.syncVersion` y se retira `forgetAll`, confiando en `forgetSettled` y en la monotonía de versiones. Cubierto en `ConcurrentEditSyncTest.kt:310-322`. |
| **H53 / R54** | Baja / Media | **Resuelto** | `FavoriteSyncSequencesTest.kt:38, 43-46, 205-209, 261` corrige el recuento (`3 × 7³ = 1.029` secuencias; 343 por inicio), añade `TOGGLE_BEFORE_A_PUSH_WITH_LOST_RESPONSE` y usa `Instant.now()` en el reloj del servidor simulado. `HANDOFF.md:24-26` refleja las cifras exactas (incluyendo la pasada única externa de `3 × 7⁴ = 7.203`). |
| **R50** | Bloqueante | **Resuelto (con caso límite en H61)** | `SentChangeDao.insertAll` (`Daos.kt:392-393`) usa `IGNORE`, `rememberSent` (`Repositories.kt:913-922`) devuelve solo lo insertado por este intento y `pushThenPullLocked` (`:1169`) llama a `forget(remembered)` ante cualquier 4xx, conservando lo de intentos anteriores sin respuesta. Cubierto en `ConcurrentEditSyncTest.kt:268-307`. Queda un caso límite si la corrutina se cancela durante el rechazo 4xx (ver **H61**). |
| **R53** | Alta | **Resuelto** | `remarkedFavorites` (`Repositories.kt:928-934`) calcula `resultVersion` (`+1`, o `+2` si el borrado previo va en el mismo lote) consultando `FavoriteRecipeDao.findRemoved` (`Daos.kt:290-292`); `unmarkedAfterwards` (`Repositories.kt:892-901`) reconoce ese alta por `resultVersion` sin depender de relojes y `forgetSettled` (`Daos.kt:406`) retiene `favorite_recipes WHERE syncVersion <= 0`. Cubierto en `ConcurrentEditSyncTest.kt:601-621` y `FavoriteSyncSequencesTest.kt`. El recurso a relojes cuando el favorito recuperado no se conocía en Room queda documentado en `HANDOFF.md:31`. |
| **R55** | Baja | **Parcialmente resuelto y aplazado en el resto** | `applyPullPage` (`Repositories.kt:883`) ya solo ejecuta `forgetSettled` cuando `sent.isNotEmpty()`. El tratamiento por lotes de recetas borradas (`settleContentOfDeletedRecipe`) queda aplazado y declarado en `HANDOFF.md:34`. |

---

## Hallazgos nuevos

### H60 — Media (hueco parcial en la corrección de R52/H51 y matiz omitido en `HANDOFF.md` · no impide aprobar)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:179-180` (`asSentChange`), `:697-720` (`StockRepository.update`), `:904-907` (`sentFromHere`), `:1563-1581` (`FamilyNoteRepository.update`); `HANDOFF.md:21, 30-35`.
- **Origen:** Introducido parcialmente al combinar el `PUT` REST sin versión base (comportamiento anterior mantenido a propósito) con la comprobación estricta de `resultVersion = base + 1` (añadida en esta ronda).
- **Problema:** `asSentChange(familyId)` presupone la invariante de `SyncService.push`: si el cambio llega, el servidor pasa de `base` a `base + 1` (porque `pushSync` rechaza con 409 cualquier otra versión). Sin embargo, `StockRepository.update` y `FamilyNoteRepository.update` llaman a `PUT` REST sin `baseSyncVersion` —precisamente para aplicar la edición aunque falte un cambio reciente de otra persona—, por lo que en el servidor la versión resultante puede ser `> base + 1`. En ese caso `sent_changes` apunta `base + 1`, `sentFromHere` no reconoce la versión real del servidor en la descarga del 409 y el cambio posterior (edición o borrado) se pierde.
- **Escenario concreto:**
  1. Un artículo de despensa (`s-1`) o una nota (`n-1`) está en Room en `v3` (`cantidad = 1`). Otra persona lo edita en el servidor (`v4`, `cantidad = 2`) y el móvil aún no ha sincronizado (la sincronización periódica es cada 30 min). *(También ocurre con una sola persona tras dos ediciones REST seguidas con respuesta perdida antes de sincronizar: `v3 → v4 → v5`, quedando Room en `-3`.)*
  2. La persona edita `s-1` con red a `cantidad = 5`. `api.updateStockItem` llega al servidor, que lo guarda en **`v5`**, pero la respuesta se pierde (`IOException`).
  3. El `catch` guarda `cantidad = 5, syncVersion = -3` en Room y registra en `sent_changes` `(s-1, resultVersion = 4, hash(5))`.
  4. Antes de la siguiente sincronización, la persona borra `s-1` (`deleted = true, syncVersion = -3`) o lo corrige a `cantidad = 7`.
  5. `pushThenPull` envía `baseSyncVersion = 3` → el servidor (en `v5`) responde `409` → `recoverFromConflict` descarga `v5 (cantidad = 5, deleted = false)` → `sentFromHere` busca `resultVersion == 5` y devuelve `false` → `mergePulled` aplica el servidor: **la corrección se pierde o el artículo/la nota borrados reaparecen**.
  6. `HANDOFF.md:21` afirma sin matiz que tras editar despensa o notas con red y sin respuesta «borrarlo después no lo hace reaparecer», sin anotar esta condición en *Residuos*.
- **Propuesta mínima:** Documentar este residuo acotado en `HANDOFF.md` junto al de altas REST duplicadas; en una tarea posterior, añadir validación de campos de despensa y notas en Android y pasar sus ediciones al flujo común Room → `SyncRepository` (o, si se decide conservar LWW por REST, asumir explícitamente ese residuo).

### H61 — Baja (introducido por este cambio en la corrección de R50 · no impide aprobar)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1158-1169` (`SyncRepository.pushThenPullLocked`).
- **Origen:** Introducido por este cambio (ronda 2).
- **Problema:** `forget(remembered)` ante un rechazo 4xx (`:1169`) se ejecuta fuera de `withContext(NonCancellable)` y después de `currentCoroutineContext().ensureActive()` (`:1166`). Si la corrutina se cancela mientras `api.pushSync` está recibiendo un `409`, `400` o `403`, `ensureActive()` relanza `CancellationException` antes de limpiar `remembered`. Además, `forget(remembered)` no comprueba `acceptsAcks(session)` dentro de `transactor.run` (a diferencia de `applyAcks` y `applyPullPage`) y abre transacción incluso si `remembered` está vacío.
- **Escenario concreto:**
  1. Un producto de la compra (`i-1`) está en `v3` (`checked = false`). Otra persona lo marca en el servidor (`v4`, `checked = true`).
  2. Android también lo marca (`-3`) e inicia `pushSync`, que inserta `(i-1, 4, hash(true))` en `sent_changes`.
  3. Mientras la petición está en vuelo, la persona de Android vuelve a desmarcar `i-1` y cierra la app (cancelando `viewModelScope` de `syncSoon`) o WorkManager detiene el worker.
  4. `NonCancellable` deja terminar `api.pushSync`, que recibe `409`; al salir del bloque, `:1166` lanza `CancellationException` y omite `:1169`. La huella del envío rechazado permanece en `sent_changes` y, en la siguiente sincronización, `mergePulled` reconoce `v4` como propio y desmarca el producto de la otra persona (reproduciendo R50).
- **Propuesta mínima:** Capturar `HttpException` dentro del bloque `withContext(NonCancellable)` existente y ejecutar `if (e.isRejection() && remembered.isNotEmpty()) transactor.run { if (acceptsAcks(session)) database.sentChangeDao().forget(remembered) }` antes de relanzar `e`.

---

## Valoración de diseño, riesgos y documentación

- **Qué ve y qué conserva cada persona (red, sin red, respuesta perdida y cambios simultáneos):**
  - *Favoritos (H25 y R53):* Marcar y quitar se guardan en una transacción de Room y suben de inmediato con `syncSoon`. El caso de quitar un favorito antes de que su alta llegue al servidor con respuesta perdida queda resuelto sin depender de relojes cuando Room conoce el favorito retirado anterior; solo recurre a comparar relojes si el servidor recupera un favorito desconocido aquí (residuo ya declarado). Las 1.029 secuencias de 3 pasos (y la comprobación externa de 7.203 de 4 pasos) dan buena confianza frente a reapariciones y bucles con un usuario.
  - *Recetas, contenido y borrados (H27, R35, H37, R36):* Borrar una receta la oculta al instante y `observeAllIngredients` (`Daos.kt:60-64`) retira de inmediato sus ingredientes tanto de las sugerencias de la compra como del filtro por despensa. Al confirmarse el borrado (por pull o por ACK), `settleContentOfDeletedRecipe` limpia ingredientes y pasos locales; el contenido sustituido por el servidor se retira al descargar, y los choques multipágina con contenido pendiente (R36) quedan cubiertos.
  - *Ediciones tras respuesta perdida (R6, H34, R50, R51):* En todas las entidades subidas por `SyncRepository`, exigir `(id, resultVersion, content)` y olvidar lo apuntado en un rechazo 4xx evita tanto perder cambios propios tras respuesta perdida como pisar cambios ajenos en versiones posteriores o tras un rechazo. Quedan acotados los residuos de contenido idéntico de otra persona en `base + 1` tras un envío que nunca llegó (inevitable sin cambiar el servidor), H60 en ediciones REST con Room atrasado y H61 ante cancelación durante un 4xx.
  - *Sin permiso (`MEMBER`):* `FORBIDDEN_FAVORITE` y `FORBIDDEN_DELETE` informan con claridad; en borrados se explica honestamente que lo quitado sigue estando para los demás.
- **Actualización desde la 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - `MIGRATION_4_5` (`AppContainer.kt:129-133`) coincide exactamente con `Entities.kt:155-156` y `5.json:761-797`, está registrada en `AppContainer.openDatabase` (compartido por app y widgets) y es estrictamente aditiva: conserva intacto lo pendiente de la 1.5.0 (y encadena `3 → 4 → 5` desde la 1.4.1). `UpgradeSyncTest.kt:200-212` valida la apertura real con esquema `4.json` → Room 5 y el uso posterior de `sent_changes`.
  - La vuelta atrás antes de publicar sigue siendo inmediata en Git; una vez publicada una versión con Room 5, requiere una versión hacia delante manteniendo Room ≥ 5, tal como declara `HANDOFF.md:35`.
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - `sent_changes` solo almacena `(id, resultVersion, sha256, familyId)`, sin texto claro adicional sobre lo que ya reside en Room, y todas las consultas de `SentChangeDao` filtran por `familyId` (sin fuga entre familias al cambiar de familia activa).
  - Al formar parte de `RecetasDatabase` (`RecetasDatabase.kt:18`), `database.clearAllTables()` la vacía automáticamente al cerrar sesión, borrar la cuenta, cambiar de servidor con sesión abierta o iniciar sesión con otro usuario/servidor (protegido por `pendingWipe` y `invalidateCache()`). `rememberSent` comprueba `isCurrent(session)` dentro de la transacción; `StockRepository.update` y `FamilyNoteRepository.update` comprueban `liveItem`/`liveNote` dentro de la transacción, por lo que no escriben en `sent_changes` tras vaciar Room (manteniendo acotado el caso R25 en el sprint 6.2). Como mejora menor no bloqueante, `SessionChangeSyncTest` sigue sin aserción explícita sobre `sent_changes`.
- **Proporcionalidad:**
  - La solución es proporcionada y consistente con la arquitectura offline-first sin tocar backend ni contratos: retira `deleteRow` y cinco endpoints REST ya innecesarios, reduce carreras y añade una tabla auxiliar mínima con limpieza automática.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `docs/roadmap.md:18, 44` refleja fielmente lo cubierto en este sprint 2.2 (H25, H27, R6, H34, R35, H36/R36, H37).
  - `HANDOFF.md` es fiel al código, a las pruebas y a las limitaciones de lo probado (incluido declarar honestamente que el emulador no se repitió tras la ronda 1), salvo el matiz señalado en **H60** sobre el alcance de R52/H51 cuando Room va atrasado respecto al servidor.

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Nada (cero hallazgos Bloqueantes ni Altos).
- **Puede ir a una tarea posterior (o ajustarse en un commit pequeño si hubiera ronda 3):**
  - **H60** (Media): matizar el residuo en `HANDOFF.md` y valorar pasar las ediciones de despensa y notas a Room + `SyncRepository` con validación previa de campos.
  - **H61** (Baja): mover `forget(remembered)` dentro de `withContext(NonCancellable)` con `acceptsAcks(session)` y guarda de lista no vacía.
  - Aserción explícita de vaciado de `sent_changes` en `SessionChangeSyncTest`, el tratamiento por lotes de recetas borradas (**R55**) y los residuos ya declarados (duplicados al crear despensa/notas por REST con respuesta perdida, fila no válida que bloquea el lote, avisos de conflicto en el sprint 2.3 y cierre/cambio de sesión en el sprint 6.2).

---

## Validación

- **Ejecutada (inspección en solo lectura sobre `.superpowers/revision-20/`, sin reejecutar comandos):**
  - Revisión completa de `diff-tarea.patch`, `diff-ronda2.patch`, `log.txt`, los informes de ronda 1 (`ronda1-codex.md`, `ronda1-antigravity.md`), `evidencia.json` (`gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, 140,5 s sobre `f1d659a442abc43535c22572d69f7dff70b7fc44` y coincidencia exacta de los 19 archivos de `owned_paths`), `tests.txt` (recuento independiente confirmado: 339 pruebas en 34 clases, 0 omitidas/fallos/errores), `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas en pruebas y documentación) y todas las fuentes aportadas (`Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `SyncService.java`, `HANDOFF.md`, `roadmap.md` y las suites de pruebas).
- **No ejecutada:**
  - Google Antigravity no ha ejecutado Gradle, compilaciones, mutaciones ni herramientas de escaneo (sesión en solo lectura).
  - Según lo declarado en `HANDOFF.md` y el encargo: la prueba en emulador (API 33) se ejecutó con el código de la ronda 1 y **no se repitió** tras los cambios de la ronda 2 (incluido el cambio de `MIGRATION_4_5` que añade `resultVersion`); tampoco se ha probado en móvil real, compilación release ni actualización sobre un APK 1.5.0 instalado.
  - Sin pruebas automatizadas para: respuesta perdida en `StockRepository.update`/`FamilyNoteRepository.update` con Room atrasado respecto al servidor (H60), cancelación de corrutina durante un rechazo 4xx en `pushSync` (H61) ni vaciado explícito de `sent_changes` en `SessionChangeSyncTest`.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

Los bloqueantes y hallazgos altos de la ronda 1 están corregidos y respaldados por pruebas; quedan dos reservas acotadas (H60 Media y H61 Baja) que no impiden aprobar ni integrar esta tarea.
