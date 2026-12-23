Commit: 17628259cdb0e2403afa3d5af0d0cbb6624d543d
Evidencia-SHA256: f52333f7f57043a8e2d1d91cb633c47f8d01d2f155d8b72b0b4ec339d892b53c
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

Revisión de diseño y riesgo (ronda 1 de 3) de `fix-2026-12-23-cambios-perdidos-sync` (`aea0fb2a..17628259`, solo Android, Room 4 → 5).

## Hallazgos

### H50 — Alta (introducido por este cambio · impide aprobar)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:777-781` (`toggleFavorite`), `:994-999` (`deleteRecipe`), `:1027-1032` (`deleteStockItem`), `:1051-1056` (`deleteNote`); en relación con `Repositories.kt:629-638`, `:715-724`, `:1490-1505`, `:1557-1566` y `SyncWorker.kt:35, 40-42`.
- **Problema:** Al pasar favoritos y borrados de recetas, despensa y notas de REST directo a solo Room + `SyncRepository`, `RecetasViewModel` no se ha actualizado para invocar `syncSoon(...)` (como sí hacen `saveRecipe` en `:989` y `shoppingWrite` en `:826`). Quedan delegados únicamente al observador `uploadPendingWhenOnline` → `SyncWorker.enqueuePending`, que programa un retardo inicial de 10 s (`PENDING_DELAY_SECONDS = 10L`), incumpliendo el contrato del propio `SyncWorker.kt:40-42` (*«Con red, la pantalla lo sube antes de que pase la espera y este trabajo no hace ninguna llamada»*).
- **Escenarios concretos:**
  1. **Pérdida con red al cerrar sesión (regresión respecto a 1.5.0):** Con red, alguien borra una receta, artículo de despensa o nota (la UI emite de inmediato `"Receta eliminada"` / `"Artículo de stock eliminado"` / `"Nota eliminada"`) o marca/quita un favorito, y cierra sesión antes de que pasen 10 s. `logout()` llama a `wipeLocalCaches()` (`database.clearAllTables()`) antes de que el cambio haya salido al servidor: al volver a entrar, lo borrado reaparece y el favorito se perdió. Antes de este cambio, la llamada REST terminaba antes del mensaje de confirmación.
  2. **Cambio de familia dentro de los 10 s:** Alguien borra una receta o marca un favorito en la familia A y cambia a la familia B (`switchActiveFamily`) antes de los 10 s. Al despertar `SyncWorker`, `hasPending()` y `pushThenPull()` consultan `sessionStore.familyId` (ya es la familia B) y no suben nada de la familia A; el cambio queda retenido localmente hasta volver a la familia A (o se pierde si cierra sesión antes).
  3. **Retardo y silencio ante 403:** Con red, estas cuatro acciones tardan ≥10 s (más las restricciones de WorkManager) en llegar al resto de la familia, y si un `MEMBER` (o un `ADMIN` degradado en el servidor) borra o marca favoritos, `SyncWorker` descarta el `403` sin mostrar aviso al usuario.
- **Propuesta mínima:** Añadir `RecetasViewModel.kt` (y sus pruebas) al alcance de la tarea y llamar a `syncSoon(...)` tras `favoriteRepository.toggle`, `recipeRepository.delete`, `stockRepository.delete` y `familyNoteRepository.delete`, con un mensaje de permiso acorde en caso de `403`.

### H51 — Alta (parcialmente anterior, agravado por este cambio y hueco en R6 / `HANDOFF.md` · impide aprobar)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:689-712` (`StockRepository.update`), `:1533-1551` (`FamilyNoteRepository.update`); `ConcurrentEditSyncTest.kt:74-76, 176-195`; `HANDOFF.md:15, 22-24`.
- **Problema:** `StockRepository.update` y `FamilyNoteRepository.update` siguen enviando ediciones directamente por REST (`PUT`) sin registrar el resumen en `sent_changes`. Además de dejar sin cubrir R6 en la ruta real con red de despensa y notas, **este cambio introduce una regresión al borrar tras editar**: antes, borrar con red llamaba a REST `DELETE` (sin comprobación de `baseSyncVersion`) y borraba igualmente; ahora `StockRepository.delete` y `FamilyNoteRepository.delete` suben siempre por `SyncRepository` con `baseSyncVersion`. Por otro lado, `HANDOFF.md:22-24` solo declara el residuo de duplicados al *crear* despensa o notas por REST y omite el de *edición*, y `ConcurrentEditSyncTest` no lo detecta porque stubbea `updateStockItem` y `updateNote` lanzando `IOException("sin red")` sin simular que el `PUT` llegó al servidor.
- **Escenario concreto:** Con red, alguien edita `"Leche"` en la despensa (`2 → 5`, versión en servidor `3 → 4`) o una nota (`"Primera"`, `3 → 4`); el `PUT` REST llega al servidor pero se pierde la respuesta (`IOException`). El `catch` guarda la fila en Room con `syncVersion = -3` sin anotar nada en `sent_changes`. Acto seguido (antes de que suba `SyncWorker`, o sin red), la persona corrige el valor a `7` / `"Segunda"` o **borra** el artículo/la nota (Room queda con `syncVersion = -3, deleted = true`). Al sincronizar, `pushSync` envía `baseSyncVersion = 3` → recibe `409` → `recoverFromConflict` descarga la versión `4` (`5` / `"Primera"`) → `sentFromHere` devuelve `false` → `mergePulled` descarta la corrección o **hace reaparecer el artículo/la nota borrados**.
- **Propuesta mínima:** Registrar el `contentDigest()` en `sent_changes` antes de `api.updateStockItem` / `api.updateNote` (cuando `pushBaseVersion(current.syncVersion) != null`) y limpiarlo dentro de la transacción de escritura si el `PUT` confirma (`syncVersion > 0`), o pasar también esas ediciones por Room + `SyncRepository` (si se validan sus campos antes). Añadir prueba de respuesta perdida en `updateStockItem` y `updateNote` seguidas de edición y de borrado, y alinear `HANDOFF.md`.

### H52 — Media (introducido por este cambio · no bloquea por sí sola, recomendable cerrar antes de publicar Room 5)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Entities.kt:154-155` (`SentChangeEntity`); `Repositories.kt:211-212` (`mergePulled`), `:889-892` (`sentFromHere`), `:898-906` (`rememberSent`); `Daos.kt:394-405` (`SentChangeDao.forgetSettled`).
- **Problema:** `sent_changes` solo guarda `(id, content, familyId)` sin asociar la versión esperada del servidor, y `mergePulled` no exige `remote.syncVersion == base + 1`. Un push aceptado con `baseSyncVersion = B` solo puede producir en `SyncService` la versión `B + 1`; sin embargo, `sentFromHere` acepta cualquier versión futura con el mismo hash. Además, cuando `mergePulled` rebasa una fila pendiente (p. ej. `-3 → -4`), `forgetSettled` no borra el hash anterior porque la fila sigue con `syncVersion < 0`.
- **Escenarios concretos:**
  1. Un producto `"Pan"` de la compra está en `v3` (`checked = false`). Persona A lo marca (`-3`), su push guarda `(i-1, hash(checked=true))` y llega al servidor (`v4`), con respuesta perdida; A lo desmarca (`-3`). Mientras A sigue sin sincronizar, Persona B ve `"Pan"` marcado (`v4`), lo desmarca (`v5`) y más tarde lo vuelve a marcar (`v6`, `checked = true`). Al sincronizar A (`base = 3` → `409`), llega `v6`: pese a que el salto `3 → 6` prueba al menos dos cambios ajenos posteriores, `sentFromHere` reconoce `v6` como propio y el reintento **pisa el cambio de B y desmarca `"Pan"`**.
  2. Tras rebasar un cambio pendiente de `-3` a `-4` sin llegar a confirmarlo, el hash enviado desde `base = 3` permanece en `sent_changes` y puede coincidir con una edición posterior de otra persona en `v5`.
- **Propuesta mínima:** Aprovechando que Room 5 aún no se ha publicado (evitando una futura `MIGRATION_5_6`), incluir `expectedVersion: Long` (`base + 1`) en `SentChangeEntity` (clave primaria `["id", "expectedVersion", "content"]`) y en `MIGRATION_4_5` / `5.json`, y comprobar `(remote.id, remote.syncVersion, remote.contentDigest())` junto con `remote.syncVersion == base + 1` en `mergePulled` (olvidando en `forgetSettled` las entradas con versión ya superada). Quedará como residuo menor, inherente a no cambiar el servidor, la colisión en un único salto (`B → B + 1`) si un intento falló sin llegar al servidor y otra persona escribió exactamente el mismo contenido de baja entropía.

### H53 — Baja (introducido por este cambio · no impide aprobar)
- **Ubicación:** `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/FavoriteSyncSequencesTest.kt:38, 43-45, 254`.
- **Problema:** El comentario en `:38` afirma *«Son miles de secuencias»* (y el encargo indica 3.888), pero con 6 valores en `Step` y `SEQUENCE_LENGTH = 3` las tres subclases ejecutan `3 × 6³ = 648` secuencias (`216` cada una; 3.888 correspondería a `SEQUENCE_LENGTH = 4`).
- **Propuesta mínima:** Ajustar el comentario (o subir `SEQUENCE_LENGTH = 4` si el tiempo de suite lo permite, lo que además cubriría secuencias de 4 pasos como marcar → respuesta perdida → quitar → volver a marcar).

---

## Valoración del diseño, riesgos y documentación

- **Qué funciona bien:**
  - **H25 (favoritos):** Leer y escribir dentro de una única transacción en `FavoriteRepository.toggle`, retirar `deleteRow` y eliminar `missing` en `reconcileAcks` (verificado que ningún repositorio borra ya físicamente filas `SyncRow` desde la UI) simplifica el diseño y elimina la carrera de cambio de identificador.
  - **H27, R35, H37 y R36:** Añadir `AND r.deleted = 0` en `RecipeIngredientDao.observeAllIngredients` retira de inmediato (también para filas huérfanas heredadas de 1.5.0) los ingredientes de recetas borradas de las sugerencias de la compra y del filtro por despensa. `settleContentOfDeletedRecipe` limpia ingredientes y pasos al confirmar el borrado tanto por pull como por ACK, y `RecipeSaveTest` prueba el choque multipágina con contenido pendiente (R36).
  - **Proporcionalidad:** Unificar favoritos y borrados en el flujo Room → `SyncRepository` reduce código y superficie de carreras; `sent_changes` es una solución proporcionada sin cambios de servidor ni de contrato una vez corregidos H50–H52.
- **Residuo declarado de `unmarkedAfterwards` (`Repositories.kt:881-886`):** Correctamente declarado en `HANDOFF.md:22`. Al comparar `Instant.parse(it.updatedAt)` (reloj del móvil) contra `Instant.parse(remote.updatedAt)` (reloj del servidor): si el reloj del móvil va atrasado aunque sea pocos segundos, un favorito recién quitado tras respuesta perdida puede reaparecer y olvidarse (`forgetUnsentDeletes`); si va adelantado, un borrado previo sin confirmar puede quitar un favorito que otra persona marcó después. Aceptable como residuo documentado mientras no haya cambio de contrato en el servidor.
- **Actualización desde 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - *Actualización:* `MIGRATION_4_5` (`AppContainer.kt:129-133`) coincide exactamente con `5.json`, es estrictamente aditiva y no altera ninguna tabla existente, por lo que conserva todo lo pendiente de 1.5.0 (y encadena `MIGRATION_3_4` + `MIGRATION_4_5` desde 1.4.1).
  - *Vuelta atrás:* Hoy es trivial en Git porque ninguna versión con Room 5 se ha publicado. Una vez publicada una versión con Room 5, volver a un APK con Room 4 no es posible por degradación de `versionCode` en Android y un build de vuelta atrás con `version = 4` fallaría al arrancar por falta de migración `5 → 4` (`AppContainer.kt:100-103`); además, 1.5.0 no tenía `forgetUnsentDeletes` para recetas, despensa, notas ni favoritos, por lo que cualquier borrado pendiente con `syncVersion = 0` quedaría reintentándose en bucle. Cualquier vuelta atrás tras publicar deberá ser una versión hacia delante (manteniendo Room ≥ 5) o reinstalación previa sincronización.
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - `sent_changes` solo guarda `(id, sha256, familyId)`, sin texto claro adicional sobre lo que ya está en Room, y todas las consultas de `SentChangeDao` filtran por `familyId` (sin fuga entre familias).
  - Al estar declarada en `RecetasDatabase` (`RecetasDatabase.kt:18`), `database.clearAllTables()` la vacía en `logout()`, `deleteAccount()`, cambio de servidor logueado y cambio de usuario/servidor en `AuthRepository.login()`, con protección fail-closed (`pendingWipe`) y comprobación `isCurrent(session)` dentro de la transacción de `rememberSent` (`Repositories.kt:900-901`). Como detalle de cobertura (no bloqueante), ninguna prueba en `SessionChangeSyncTest` verifica explícitamente el vaciado de `sent_changes` al cambiar de usuario/sesión.
- **Coherencia con `HANDOFF.md` y `docs/roadmap.md`:**
  - `roadmap.md:18, 44` refleja fielmente el alcance del sprint 2.2 (incluido R36).
  - `HANDOFF.md:16-18, 22-24` discrepa en dos puntos vinculados a H50 y H51: omite el residuo de respuesta perdida al *editar* despensa o notas por REST (solo declara el de *crear*), y afirma que marcar/quitar/borrar van por sincronización sin advertir el retardo de 10 s por no invocar `syncSoon`.

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar (corregir en esta tarea):** **H50** (Alta) y **H51** (Alta).
- **Recomendado en la misma ronda (sin coste de migración extra antes de publicar Room 5):** **H52** (Media). Si no se corrige aquí, requeriría `MIGRATION_5_6` una vez publicada la app.
- **Puede ir a una tarea posterior (o ajustarse en la misma ronda):** **H53** (Baja), añadir una aserción de vaciado de `sent_changes` en `SessionChangeSyncTest`, y los residuos anteriores sin sprint ya declarados (creación duplicada de despensa/notas por REST con respuesta perdida y validación de fila no válida que bloquea el lote).

---

## Validación

- **Ejecutada (revisada sobre la evidencia aportada en `.superpowers/revision-19/`, no reejecutada por Antigravity en modo solo lectura):**
  - Lectura completa del diff (`diff-tarea.patch`), historial (`log.txt`), `evidencia.json` (`gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, 93,4 s sobre `17628259cdb0e2403afa3d5af0d0cbb6624d543d`), `tests.txt` (331 pruebas Android, 0 omitidas/fallos/errores), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI `example.test` no verificadas en pruebas y documentación) y las fuentes completas provistas (`Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `SyncService.java`, `HANDOFF.md`, `roadmap.md` y las suites de pruebas).
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, compilaciones ni pruebas (sesión en modo solo lectura).
  - Según lo declarado en `HANDOFF.md` y el encargo: no probado en móvil real, sin compilación release ni actualización sobre un APK 1.5.0 instalado.
  - Sin pruebas automatizadas para: sincronización inmediata tras `toggleFavorite`/`deleteRecipe`/`deleteStockItem`/`deleteNote` (H50), respuesta perdida en `api.updateStockItem`/`api.updateNote` seguida de edición o borrado (H51), colisión de `sent_changes` tras saltos de versión `> base + 1` (H52) ni vaciado explícito de `sent_changes` al cerrar sesión o cambiar de usuario.
