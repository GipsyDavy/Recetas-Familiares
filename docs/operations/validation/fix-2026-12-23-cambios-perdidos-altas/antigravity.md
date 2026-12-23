Commit: 5d2a2772b15d804d39e3ffa2bcc338eff1942e29
Evidencia-SHA256: 7ddd8f7e75766cc1267fbea2b3eb7954b4800d4a4850472a56f1df62a3706eba
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión de diseño y riesgo (ronda 3 de 3, la última) de `fix-2026-12-23-cambios-perdidos-altas` (`aea0fb2a..5d2a2772`, corrección desde ronda 2 `f2431e45`, solo Android, Room 4 → 5). Revisión exclusivamente en lectura sobre los archivos preparados en `C:/tmp/w22/.superpowers/revision-26/`, sin modificar archivos, sin ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** Los dos bloqueantes de la ronda 2 (**R90 / H90** en su escenario original y **R91**) quedan resueltos y cubiertos por pruebas; **R92** y **H91** están bien aplazados. Se identifican tres bordes residuales de severidad **Baja** (**H100**, **H101** y **H102**), ninguno con pérdida de datos ni riesgo de aislamiento entre familias, que no impiden integrar y pueden atenderse en una tarea posterior o precisarse en la documentación de cierre.

---

## Estado de los hallazgos de la ronda 2

| ID | Severidad (ronda 2) | Estado en `5d2a277` | Comprobación en código y pruebas |
|---|---|---|---|
| **R90 / H90** | Alta (Codex) / Baja (Antigravity) | **Resuelto en su escenario original** | `pushThenPullLocked` (`Repositories.kt:1199-1200`) descarga antes de subir cuando hay marcas pendientes (`findPendingCreate`, sin el tope de 50 páginas: `MAX_FULL_PULL_PAGES = 1000`), y `settledMarks` (`Repositories.kt:895-901, 939-945`) descarta como `(deleted = true, syncVersion = 1L)` cualquier marca pendiente cuya versión esperada máxima en `sent_changes` ya alcanzó o superó el favorito remoto de otro identificador, limpiando luego `sent_changes` con `forgetSettled`. Verificado en `ConcurrentEditSyncTest.kt:552-567, 1299-1398` y en `FavoriteSyncSequencesTest.kt:44-49, 99-110, 174-179` (512 secuencias × 3 estados iniciales × 3 desenlaces, incluido `REMOVED_BY_ANOTHER` y `TOGGLE_WHILE_PULLING`). Subsisten un subcaso más estrecho cuando el favorito remoto ya estaba activo al descargar (**H100**) y una carrera sub-milisegundo previa a `readPendingBatch` (**H101**). |
| **R91** | Media (Codex) | **Resuelto** | `FamilyNoteEntity.toSend(deletedRecipes)` (`Repositories.kt:1093-1094`) se reutiliza en `applyPullPage` (`Repositories.kt:904-910`) para comparar cada nota pendiente como se envió (sin la receta en borrado), mientras el callback `withVersion` devuelve `pendingNotes.getValue(row.id).copy(syncVersion = version)` para conservar `recipeId` en Room si la nota sigue pendiente. Así una nota ya subida se consolida aunque llegue en una página anterior al borrado de su receta y no provoca una subida redundante. Verificado en `ConcurrentEditSyncTest.kt:505-549, 571-584` (nota `v-3` y `v0`, repetida o no, antes y después del borrado, y edición posterior que conserva `recipeId`). Subsiste un borde muy acotado si el borrado de la receta se rechaza en la misma página (**H102**). |
| **R92** | Media (Codex) | **Bien aplazado** | Anterior a esta tarea (`RecipeRepository.refresh/loadPage` y `StockRepository.refresh` ya carecían de comprobación de generación de caché en `aea0fb2`). Anotado en `HANDOFF.md:60` y recogido en el sprint 6.2 de `docs/roadmap.md:25` (como R18). |
| **H91** | Baja (Antigravity) | **Bien aplazado** | `docs/roadmap.md:19, 22` está fuera de `owned_paths` de esta tarea; anotado en `HANDOFF.md:61` para corregirlo en el commit de cierre. |

---

## Hallazgos nuevos

### H100 — Baja — Si el favorito ya llega activo en la descarga previa, la marca local no se liquida ni se apunta en `sent_changes`, y una respuesta perdida seguida de retirada ajena vuelve a marcarlo (y `HANDOFF.md` acota de más el residuo)

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:895-901, 939-945, 971-977`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:301-302`
  - Contraste servidor (sin cambios en esta tarea): `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:931-942`
  - Documentación: `HANDOFF.md:47-48`
- **Origen:** **Introducido / dejado abierto por la corrección de R90 en esta ronda** (`settledMarks` solo actúa cuando existe entrada en `sent_changes`, y `remarkedFavorites` solo consulta `findRemoved` con `deleted = 1`).
- **Escenario concreto:**
  1. La receta `r-1` no está marcada (ya sea por primera vez o tras haber estado borrada en `f-B (v2, deleted = true)`).
  2. Persona B marca `r-1` (incluso horas antes mientras A está sin red): el servidor guarda `f-B (v1 o v3, deleted = false)`.
  3. Persona A (sin haber descargado aún el cambio de B) marca `r-1`: Room crea `f-A (v0, deleted = false)`.
  4. A sincroniza (`pushThenPull`):
     - La descarga previa (`Repositories.kt:1199-1200`) trae `f-B (v1 o v3, deleted = false)` y lo escribe en Room (en el caso `v2`, sobrescribiendo `f-B (v2, deleted = true)`).
     - `settledMarks` no liquida `f-A` porque `sent_changes` aún está vacía (`expected == null`).
     - `readPendingBatch` sigue encolando `f-A`.
     - `remarkedFavorites` llama a `findRemoved("r-1", familyId)` (`deleted = 1 AND syncVersion <> 0`), que devuelve vacío porque `f-B` está activo (`deleted = 0`). **No se apunta nada en `sent_changes` para `f-A`.**
     - `pushSync` envía `f-A`; el servidor (`SyncService.java:935-942`) deja `f-B` intacto y responde `[f-B, f-A (v1, deleted = true)]`, pero **se pierde la respuesta (`IOException`)**.
  5. Antes del reintento de A, B quita el favorito: el servidor deja `f-B (v2 o v4, deleted = true)`.
  6. A reintenta sincronizar: la descarga previa trae `f-B (v2 o v4, deleted = true)`, `sent_changes` no tiene nada para `f-A`, `settledMarks` no la descarta y `pushSync` reenvía `f-A`, que **restaura `f-B` a `v3` o `v5 (deleted = false)`**, deshaciendo la retirada de B.
  - El mismo recorrido ocurre con una sola persona que marca (respuesta perdida → `f-B v3`), quita, vuelve a marcar (`G2`) y pierde la respuesta de `G2` antes de que B quite el favorito. Además, incluso sin perder ninguna respuesta, el cliente realiza un `pushSync` innecesario de `f-A` cuando el servidor ya tenía `r-1` marcada.
  - Por eso el residuo de `HANDOFF.md:47-48` (*«Si dos personas marcan por primera vez la misma receta entre la descarga previa y la subida…»*) es más estrecho que el comportamiento real: no exige «por primera vez» ni que B marque entre la descarga previa y la subida.
- **Propuesta mínima:** En `applyPullPage`, tras `merged(...).map { unmarkedAfterwards(...) }`, liquidar también como `(deleted = true, syncVersion = 1L)` toda marca pendiente (`!mark.deleted && mark.id != remote.id && mark.recipeId == remote.recipeId`) para la que ya quede un favorito remoto activo y confirmado (`!remote.deleted && remote.syncVersion > 0`) en el resultado final de la fusión (evitando así interferir con un borrado pendiente del propio `remote`, que `mergePulled` habría omitido). Mientras no se aplique, precisar la redacción de `HANDOFF.md:47-48` al cerrar.
- **Puede ir a una tarea posterior.** No causa pérdida de datos ni afecta al aislamiento familiar, y exige coincidir doble marcado concurrente + respuesta perdida + retirada ajena antes del reintento.

### H101 — Baja — Ventana estrecha entre la comprobación previa de marcas pendientes y `readPendingBatch`

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1199-1202`
- **Origen:** **Introducido por esta corrección** (`5d2a277`).
- **Escenario concreto:**
  1. Room conserva un favorito borrado viejo `F (v2, deleted = true)`, mientras en el servidor B ya lo marcó y volvió a quitar (`F (v4, deleted = true)`).
  2. Otro cambio pendiente (por ejemplo, despensa) dispara `pushThenPullLocked`.
  3. En la línea 1199, `findPendingCreate(familyId)` devuelve vacío (`marks = false`) y se omite la descarga previa.
  4. En la ventana previa a `readPendingBatch(familyId)` (línea 1202), la persona pulsa favorito en `r-1` (`G v0, deleted = false`).
  5. `readPendingBatch` incluye `G`; `rememberSent` calcula `expected = 3` a partir del `F (v2)` desactualizado. Si `pushSync` falla con error de red o 5xx **antes de llegar al servidor**, `(G, 3)` permanece en `sent_changes`.
  6. En la siguiente sincronización, la descarga previa trae `F (v4, deleted = true)` y `settledMarks` (`4 >= 3`) descarta `G`, aunque la marca nunca llegó al servidor.
- **Propuesta mínima:** Comprobar si hay marcas nuevas sobre el propio `batch` ya leído en transacción (`if (retry == null && batch.favorites.first.isNotEmpty())` descargar y releer el lote una sola vez), cerrando la ventana y ahorrando una consulta fuera de transacción cuando no hay marcas.
- **Puede ir a una tarea posterior.** Ventana sub-milisegundo que además exige `F` desactualizado y fallo no-4xx antes de alcanzar el servidor.

### H102 — Baja — Si el borrado local de una receta se rechaza en la misma página que una nota suya ya subida sin respuesta, la nota vuelve a subir sin cambios

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:878, 885-886, 905-910`
- **Origen:** **Introducido por la corrección de R91 en esta ronda** (`5d2a277`).
- **Escenario concreto:**
  1. Existen `r-1 (v3)` y una nota asociada `n-1 (v3, recipeId = "r-1", body = "Primera")`.
  2. A edita `n-1` a `"Segunda"` y sube; el servidor guarda `n-1 (v4, recipeId = "r-1", body = "Segunda")`, pero se pierde la respuesta (`sent_changes` conserva `(n-1, 4, digest("r-1", "Segunda"))`).
  3. Antes de sincronizar, A borra `r-1 (v-3, deleted = true)` sin volver a tocar `n-1`, mientras B renombra `r-1` (`v4, deleted = false`).
  4. A sincroniza: el envío recibe `409` (se olvida el nuevo `sent_changes`, se conserva el del paso 2).
  5. En `recoverFromConflict`, la página trae `r-1 (v4, deleted = false)` y `n-1 (v4, recipeId = "r-1", body = "Segunda")`. `recipeDao().upsertAll(recipes)` ya restauró `r-1` como viva, pero la línea 905 calcula `deletedRecipes` desde `pendingRecipes` (leído antes de `upsertAll`), por lo que `"r-1"` sigue estando en `deletedRecipes`.
  6. `n-1.toSend(deletedRecipes)` quita `recipeId` para comparar; `sentFromHere(remote)` acierta con el paso 2, pero `local.contentDigest() != remote.contentDigest()` da distinto (`null != "r-1"`), así que `mergePulled` deja `n-1` pendiente en `-4L` en vez de consolidarla en `4L`, provocando una subida redundante a `v5` en el reintento.
- **Propuesta mínima:** Calcular `deletedRecipes` en la línea 905 a partir de `database.recipeDao().findPendingDelete(familyId)` tras `upsertAll(recipes)` (o descontando de `deletedRecipes` las recetas de `recipes` que han quedado vivas).
- **Puede ir a una tarea posterior.** Secuencia muy infrecuente y sin pérdida directa de datos (solo una escritura redundante `v4 → v5` si concurre además edición offline de B en esa nota).

---

## Valoración de diseño, riesgos y documentación

- **Qué ve y qué conserva cada persona (con red, sin red, respuesta perdida y cambios simultáneos):**
  - *Favoritos:* Con la corrección de **R90/H90**, marcar y quitar funciona desde una sola vía transaccional en Room con reconciliación por versión esperada (`sent_changes`) y descarga previa sin tope de 50 páginas antes de subir marcas nuevas. Se cierra la recuperación indebida de un favorito retirado por otra persona tras respuesta perdida en todo el espacio de secuencias probado (512 secuencias por estado inicial y desenlace). Si el favorito se quita y se vuelve a marcar de forma deliberada tras una retirada ajena, la nueva marca sube correctamente (`ConcurrentEditSyncTest.kt:1379-1398`). Solo quedan los bordes estrechos de **H100** y **H101**, y el residuo declarado de comparación por reloj cuando el servidor recupera un favorito que el móvil no conocía.
  - *Notas y recetas:* Con la corrección de **R91**, las notas de una receta en borrado local conservan su `recipeId` en Room hasta que el servidor confirma el borrado (protegiendo **R71**), pero se comparan como se enviaron en cualquier orden de páginas del pull, evitando subidas redundantes a `v5` tanto en `v-3` como en `v0` (`ConcurrentEditSyncTest.kt:505-549, 571-584`). Solo queda el borde muy concreto de **H102**.
  - *Recetas, despensa, lista de la compra y permisos:* Sin regresiones respecto a la ronda 2; formularios abiertos ante fallo o borrado concurrente (`DELETED_MEANWHILE`), fusión campo a campo sin escrituras fantasma (`edited` / `asShown`), `baseSyncVersion = 0` en altas y liquidación del contenido de recetas borradas (`settleContentOfDeletedRecipe`) siguen intactos.
- **Actualización desde la 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - Sin cambios en esta ronda. `MIGRATION_4_5` (`AppContainer.kt:102, 129-133`) coincide exactamente con `SentChangeEntity` (`Entities.kt:155-156`), `RecetasDatabase` (`RecetasDatabase.kt:18-20`) y el esquema exportado `5.json` (`diff-tarea.patch:761-805`). `UpgradeSyncTest.kt:200-213` valida la migración desde `4.json` conservando pendientes y usando `sent_changes` después. Vuelta atrás: trivial antes de publicar Room 5; tras publicar, requiere versión posterior con Room ≥ 5 (`HANDOFF.md:54`).
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - Sin cambios de privacidad en esta ronda. `sent_changes` solo almacena `(id, resultVersion, sha256, familyId)`, sin texto claro adicional y siempre filtrada por `familyId` (`Daos.kt:415-431`). Se vacía con `database.clearAllTables()` en cierre de sesión, borrado de cuenta, cambio de servidor con sesión abierta y cambio de usuario o servidor al iniciar sesión (`AppContainer.kt:78`, `RecetasViewModel.kt:248-256, 306-312, 331-368`, `Repositories.kt:374-384`), con comprobaciones transaccionales `isCurrent`/`acceptsAcks`. La descarga previa de marcas en `pushThenPullLocked` aborta la subida si `pullOnce` devuelve `false` por cambio de sesión (`Repositories.kt:1200`). **R92** (listados REST de recetas/despensa sin guardia de generación) es anterior y sigue asignado al sprint 6.2.
- **Proporcionalidad:**
  - La corrección de esta ronda es mínima y proporcionada (~25 líneas en `Repositories.kt`). Añade una descarga incremental previa únicamente cuando hay una receta recién marcada como favorita (sin afectar a ediciones de recetas, despensa, notas, compra ni retiradas de favoritos) y reutiliza `toSend` para unificar envío y comparación de notas. Sin cambios en backend ni en contratos. Note como detalle menor que si la descarga previa liquida la única marca pendiente y deja `batch.isEmpty()`, `pushThenPullLocked` hace un segundo `pullOnce` incremental vacío (`Repositories.kt:1206`), inocuo para el tráfico familiar.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` refleja con exactitud el commit `5d2a277`, las 393 pruebas en verde, la prueba de emulador no repetida desde `02c28a5`, el estado de R90–R92 y H90–H91, y la autorización vigente del usuario del 2026-12-23. Única imprecisión: la línea `HANDOFF.md:47-48` acota en exceso el residuo de favoritos (**H100**). En `docs/roadmap.md:19, 22` sigue pendiente el ajuste de los dos textos de **H91** (fuera de `owned_paths`, previsto para el cierre).

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Ningún hallazgo.
- **Puede ir a una tarea posterior (o cierre documental):**
  - **H100 (Baja):** liquidar marcas locales pendientes cuando la fusión del pull ya deja un favorito remoto activo para la misma receta (y, mientras tanto, ajustar la redacción de `HANDOFF.md:47-48`).
  - **H101 (Baja):** evitar la ventana sub-milisegundo entre `findPendingCreate` y `readPendingBatch` en `pushThenPullLocked`.
  - **H102 (Baja):** calcular `deletedRecipes` en `applyPullPage` tras aplicar `upsertAll(recipes)`.
  - Aplazados ya anotados: **H91** (`docs/roadmap.md:19, 22`, al cerrar), **R92** y cierre/cambio de sesión con pendientes (sprint 6.2), punto 2 de **H83** (espacios Unicode no corrientes en `contentDigest()`), **R55/R66** (coste con mucho pendiente, sin medición), avisos de conflicto y **R31/R33** (sprint 2.3), e iOS (fuera de ámbito por decisión del usuario).

---

## Validación

- **Ejecutada (inspección en solo lectura sobre `C:/tmp/w22/.superpowers/revision-26/`, sin ejecutar comandos):**
  - Lectura íntegra de `diff-correccion.patch` (508 líneas, cambio `f2431e4..5d2a277`), las partes de esquema, DAO, entidades, repositorios y migración de `diff-tarea.patch` (`aea0fb2..5d2a277`), `log.txt`, informes de ronda 2 (`anterior-codex.md`, `anterior-antigravity.md`), `evidencia.json` (`5d2a2772b15d804d39e3ffa2bcc338eff1942e29`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, 405.111 ms, 21 rutas en `owned_paths`, `supersedes: ["fix-2026-12-23-cambios-perdidos-sync"]`), `tests.txt` (suma independiente comprobada: **393 pruebas** en 34 clases, 0 omitidas/fallos/errores), `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes) y las fuentes completas aportadas (`Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `StockScreens.kt`, `NotesScreens.kt`, `ShoppingEditors.kt`, `SyncService.java`, `HANDOFF.md`, `roadmap.md`, `ConcurrentEditSyncTest.kt`, `FavoriteSyncSequencesTest.kt`, `FavoriteAndNoteRepositoryOfflineTest.kt`, `StockRepositoryOfflineTest.kt`, `RecipeSaveTest.kt`, `SyncRepositoryE2eTest.kt`, `SyncRepositoryTest.kt`, `UpgradeSyncTest.kt` y `RecetasViewModelTest.kt`).
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación de APK, pruebas de mutación (63/65 detectadas comunicadas por el implementador), Semgrep, TruffleHog ni `owasp-compliance-checker`, ni ha recalculado localmente el SHA-256 de `evidencia.json` (se toma el del encargo) debido a la restricción de solo lectura de esta revisión.
  - Según declara `HANDOFF.md:38-41, 54`: la prueba en emulador API 33 contra servidor y base de pruebas corresponde a `02c28a5` (ronda 1) y no se ha repetido sobre `5d2a277`; tampoco se ha probado en móvil real, compilación release ni actualización sobre una instalación real de la 1.5.0.
  - `FavoriteSyncSequencesTest` no incluye intervenciones ajenas previas a la descarga (como **H100**) ni secuencias de longitud > 3.
  - iOS queda fuera de ámbito por decisión expresa del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

R90/H90 (en su escenario original) y R91 están resueltos y verificados; R92 y H91 siguen bien aplazados. Los tres bordes nuevos (**H100**, **H101**, **H102**) son de severidad Baja y no bloquean la aprobación (`APROBADA_CON_RESERVAS`). Queda pendiente la ronda 3 de Codex y, una vez ambas revisiones sean favorables, la autorización del usuario para subir, abrir PR y fusionar.
