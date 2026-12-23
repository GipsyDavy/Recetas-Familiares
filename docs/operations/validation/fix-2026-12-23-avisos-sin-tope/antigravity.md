Commit: b7b187f9adaf428d11c640e5803aebb9a35ee13f
Evidencia-SHA256: 4570e3be79ab888c576e631a084c374d5d11a5d46af27b39765068bedb88dfb9
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión independiente de diseño y riesgo (ronda 1 de 3) de `fix-2026-12-23-avisos-sin-tope` (sucesora de `fix-2026-12-23-cambios-descartados`; rango completo `889fca97f1bd0f9e3472a4ec5a9b356ab9fb8758..b7b187f9adaf428d11c640e5803aebb9a35ee13f`; corrección nueva respecto a ronda 3 en `c2ba0f18..b7b187f9` / `diff-correccion.patch`; sprint 2.3b, solo Android, migración Room 5→6, sin cambios de servidor ni de contrato). Revisión en solo lectura, sin modificar archivos, ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** El cambio nuevo en `b7b187f` resuelve con precisión el bloqueante **R195** (límite de parámetros SQLite al consolidar avisos de una lista borrada con mucho historial y al pulsar «Entendido» con muchos avisos) y la media **R196** (no retirar el aviso de un producto si la lista se borra aquí entre dos páginas de la misma descarga), sin introducir hallazgos nuevos ni regresiones de aislamiento familiar, sesión, persistencia o UI. Se mantiene **`APROBADA_CON_RESERVAS`** únicamente por las reservas no bloqueantes heredadas del tramo anterior de la tarea y ya documentadas (**H180** / **R193**, **H182**, **R192**, **R185**, **H173** y los residuos de `HANDOFF.md:35-42`, además de faltar prueba en móvil real, release y actualización desde la 1.5.0 instalada).

---

## Verificación de lo nuevo en esta tarea (`c2ba0f18..b7b187f9`)

| Origen | Estado en `b7b187f` | Comprobación en código y pruebas |
|---|---|---|
| **R195** (Alta, Codex ronda 3) | **Resuelto** | `DiscardedChangeDao.findByItemsOf(listId)` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:418-419`) sustituye `findByIds(items.map { it.id })` por una subconsulta de un único parámetro (`WHERE id IN (SELECT id FROM shopping_list_items WHERE shoppingListId = :listId)`), eliminando el tope de parámetros SQLite sin importar cuántos productos históricos tenga la lista. `DiscardedChangeDao.forget(occurrences)` (`Daos.kt:422-431`) trocea las `occurrence` en lotes de `MAX_QUERY_PARAMETERS = 999` dentro de una única `@Transaction` (`forgetChunk`), manteniendo la atomicidad al pulsar «Entendido» (sin emisiones intermedias de Room ni olvidos parciales) y haciendo 0 escrituras cuando la lista llega vacía. `findByIds` se reemplaza por `findById(id)` (`Daos.kt:414-415`, usado en `Repositories.kt:978`). Probado contra SQLite real en Robolectric con `MANY = 33_000` (por encima del tope de 32.766 de Robolectric) en `DiscardedChangeTest.kt:454-472, 593`. |
| **R196** (Media, Codex ronda 3) | **Resuelto** | En `applyPulledShopping` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1131-1136`), `noticeDao.forget(itemNotices.map { it.occurrence })` pasa dentro del `if (knownLists.any { it.id == list.id && !it.deleted } && ...)`: solo retira avisos de productos cuando efectivamente se guarda el aviso sustitutivo de su lista. Probado con borrado local entre dos páginas en `DiscardedChangeTest.kt:439-450` y ampliado el caso de producto ya perdido por `EDIT` a la misma descarga (`DiscardedChangeTest.kt:255-271`). |

### Análisis de si la corrección introduce algo nuevo

- **Aislamiento familiar y de sesión:** `findByItemsOf(list.id)` busca sobre `shopping_list_items` por el UUID de la lista recibida en `pullOnce(familyId, ...)`, sus resultados siguen filtrándose por `it.change == DiscardedChange.EDIT_OF_DELETED && it in noticed` (solo `occurrence` creadas en esta misma descarga para `familyId`), y el reemplazo exige `knownLists.any { it.id == list.id && !it.deleted }` (ya filtrado por `it.familyId == familyId` en `Repositories.kt:1118`). Todo sigue dentro de `database.withTransaction` tras `if (!isCurrent(session)) return@run null` (`Repositories.kt:938`). No abre ningún cruce entre familias ni entre sesiones.
- **Consistencia de la subconsulta con `shopping_list_items`:** todo producto que haya generado `EDIT_OF_DELETED` en una página anterior de la misma descarga fue escrito con `syncVersion > 0` por `itemDao.upsertAll(items.rows)` (`Repositories.kt:1146`) y permanece en `shopping_list_items` con su `shoppingListId` al llegar la página de la lista (`syncMutex` serializa subidas y descargas, así que `forgetDeletesUnknownToServer` no corre en paralelo). Si la persona ya pulsó «Entendido» sobre el aviso del producto entre la página 1 y la página 2, `findByItemsOf` no lo encuentra y `isLostWithParent` ya es falso (`syncVersion > 0`), evitando repetirle un segundo aviso de la lista por ese mismo producto.
- **Simetría con recetas y demás consultas `IN (:lista)`:** en recetas (`Repositories.kt:973-981`), la promoción a `EDIT_OF_DELETED` ya estaba protegida por `if (!deletedHere && lostInside)`, por lo que el escenario análogo a R196 tampoco borra un aviso previo de receta. Las restantes consultas `IN (:ids)` en el camino de descarga (`recipeDao.findByIds(changedInside)` en `Repositories.kt:984`, `listDao.findByIds` e `itemDao.findByIds` en `Repositories.kt:1116, 1118, 1140`) quedan acotadas por una página de descarga (`PULL_PAGE_SIZE = 200`, `Repositories.kt:1590`, como máximo 400 identificadores entre ingredientes y pasos en `changedInside`, lejos de 999). `upsertAll` de Room ejecuta fila a fila y no usa cláusula `IN`.
- **Concurrencia y doble pulsación en «Entendido»:** `acknowledgeDiscarded(shown)` (`RecetasViewModel.kt:945-947`) lanza `forgetDiscarded` en `viewModelScope` y Room ejecuta la `@Transaction` fuera del hilo principal; pulsar dos veces «Entendido» es idempotente y nunca afecta a avisos posteriores gracias al borrado por `occurrence`.

---

## Hallazgos nuevos (desde H190)

**Ninguno.** La corrección introducida en `b7b187f` (respecto a `c2ba0f18`) no introduce hallazgos nuevos.

### Reservas no bloqueantes heredadas (anteriores a `b7b187f`, no impiden aprobar)

| ID | Severidad | Origen | Ubicación | Estado y destino | Impide aprobar |
|---|---|---|---|---|---|
| **H180** / **R193** | Baja | Tramo inicial del sprint 2.3b (`889fca97..c2ba0f18`) | `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/DiscardedChangesDialog.kt:32, 52-61` | Aplazado al sprint 3.1 y documentado en `HANDOFF.md:36-37`: `postponed` en `remember` se reinicia al girar la pantalla, y el diálogo no indica cuántos avisos hay cuando son varios. | No |
| **H182** | Baja | Coordinación (fuera de `owned_paths`, anterior a `b7b187f`) | `docs/roadmap.md:21` (y nota en `:24`) | Previsto en el commit de cierre: la fila 2.3b sigue describiendo R33 como «no volver a subir lo que se descartó al borrar la receta» (contrario a la decisión vigente documentada en `HANDOFF.md:20-21` y probada en `RecipeSaveTest.kt:440-457`) y cita R112 solo para ingredientes (el código cubre ingredientes y pasos). Conviene alinear también en `:24` que el sprint 3.1 conservará «Más tarde» al girar. | No |
| **R192** | Media | Renumeración previa + aviso en 2.3b (`889fca97..c2ba0f18`) | `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:249-251, 378-385` | Aplazado y documentado en `HANDOFF.md:35`: quitar el primer ingrediente o paso renumera los siguientes y puede provocar un aviso de más si otra persona borra la receta. | No |
| **R185** | Media | Anterior a esta tarea (copias de 1.4 o anterior sin versión base) | `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:283-294` | Documentado en `HANDOFF.md:38`: un pendiente heredado sin versión base puede perder sin aviso. | No |
| **H173** | Baja | Tramo inicial del sprint 2.3b (`889fca97..c2ba0f18`) | `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/DiscardedChangesDialog.kt:71` | Documentado en `HANDOFF.md:41`: el aviso de un producto de la compra no indica el nombre de la lista a la que pertenecía. | No |

---

## Valoración del rango completo por criterios de diseño y riesgo

- **Comprensión para la familia y avisos que faltan, sobran o confunden:**
  - Los textos (`DiscardedChangesDialog.kt:52-79`) explican en español claro qué pasó y qué acción tomar («Revísalo por si tienes que repetir algo»), diferenciando «Lista de la compra» y «Producto de la compra» y los tres motivos (`EDIT`, `EDIT_OF_DELETED`, `DELETE`).
  - Con R195 y R196 corregidos (sumados a R190, R191 y H181 de la tarea anterior), una lista con mucho historial ya no bloquea la sincronización al borrarse y un aviso de producto aplazado no desaparece sin confirmación si la persona borra la lista entre páginas.
  - Quedan solo los residuos acotados y declarados en `HANDOFF.md:35-42` (R192, R185, H173, borrado en página anterior a un alta que sí llegó y corte de descarga entre páginas), proporcionados para una app familiar. Excluir favoritos por diseño sigue siendo razonable.
- **Proporcionalidad del diálogo con «Entendido» y «Más tarde» (muchos avisos y mientras se cocina):**
  - Ubicado en `MainShell` (`RecetasApp.kt:450`) antes de chats y pestañas, visible desde cualquier pantalla.
  - Mientras se cocina, «Más tarde» despeja la pantalla en un toque sin borrar de Room y reaparece al volver a abrir la app; «Entendido» olvida solo el lote congelado (`batch`) por `occurrence`, ahora sin tope de parámetros SQLite.
  - Con muchos avisos, `Column(Modifier.verticalScroll(rememberScrollState()))` (`DiscardedChangesDialog.kt:54`) mantiene fijos y accesibles los dos botones. Aunque `Column` no es virtualizada, en uso real el borrado de una receta o de una lista con miles de elementos se consolida en un único aviso, por lo que no introduce riesgo práctico. Quedan para el sprint 3.1 la supervivencia de «Más tarde» al girar y el recuento (**H180** / **R193**).
- **Accesibilidad:**
  - `DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)` evita perder avisos por toques accidentales.
  - Título marcado con `Modifier.semantics { heading() }` (`DiscardedChangesDialog.kt:52`), cada aviso en su propio nodo `Text` (`:56`) y botones `TextButton` de Material 3 (`:59-61`), cubiertos en `DiscardedChangesDialogTest.kt`.
- **Datos guardados en el teléfono y retención:**
  - La tabla `discarded_changes` (`Entities.kt:173-181`, `AppContainer.kt:136-140`, `RecetasDatabase.kt:19-21`, `6.json:799-850`, `identityHash: 2aa60c923ead32189c7f18096cf1e1a6`) guarda solo `id`, `familyId`, `kind`, `name`, `change` y `occurrence`, sin el contenido descartado (ni notas ni ingredientes ni instrucciones perdidas).
  - Permanece en Room solo hasta pulsar «Entendido», cerrar sesión (`logout()` → `wipeLocalCaches()` → `clearAllTables()` con marca `pendingWipe` fail-closed, `RecetasViewModel.kt:254-279`), eliminar la cuenta (`:334-348`), cambiar de servidor con sesión abierta (`:358-396`) o iniciar sesión con otro usuario o servidor (`Repositories.kt:444-455`).
- **Vuelta atrás:**
  - Sin cambios de servidor ni de contrato y sin APK publicada tras la 1.5.0 (Room 4): fusionar en `main` no despliega nada y revertir antes de publicar no afecta a ninguna familia. Una vez publicada una versión con Room 6, volver atrás exigirá una versión posterior con `versionCode` mayor y esquema ≥ 6 (`HANDOFF.md:70`).
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` refleja con exactitud el código vigente, la corrección de R195 y R196 (`:29-34`), las cifras de validación (`459` pruebas, `75` casos de fallos inyectados: `59 + 10 + 6`, siete tras ampliar pruebas `3 + 3 + 1`, `:23`), los residuos (`:35-42`) y las limitaciones de pruebas y vuelta atrás (`:69-70`).
  - `docs/roadmap.md:21` mantiene el desfase conocido (**H182**), ya previsto para el commit de cierre fuera de `owned_paths`.

---

## Qué impide aprobar y qué pasa a tareas posteriores

- **Impide aprobar:** Nada.
- **Commit de cierre (fuera de `owned_paths`):** actualizar `docs/roadmap.md:21` (**H182**, y opcionalmente añadir en `:24` la conservación de «Más tarde» al girar para el sprint 3.1).
- **Tareas posteriores (aplazables):**
  - Sprint 3.1: **H180** / **R193** (mover `postponed` a `RecetasViewModel` para sobrevivir al giro y mostrar el recuento cuando haya más de un aviso).
  - Tareas futuras: **R192** (renumeración al quitar el primer elemento ante borrado remoto), **R185** (pendientes anteriores a 1.5 sin versión base), **H173** (nombre de la lista en avisos de producto) y los dos residuos menores de descargas paginadas/cortadas (`HANDOFF.md:39-40`).
  - Antes de distribuir la próxima versión de Android a la familia: probar la migración real desde la 1.5.0 instalada (Room 4→6), compilación release y el diálogo en un dispositivo físico o emulador.

---

## Validación

- **Ejecutada (inspección en solo lectura dentro de `C:/tmp/w23b/.superpowers/revision-26/`, sin ejecutar comandos):**
  - Lectura íntegra de `encargo-antigravity.md`, `ronda3-codex.md`, `ronda3-antigravity.md`, `diff-correccion.patch` (187 líneas en 5 archivos: `Daos.kt`, `Repositories.kt`, `DiscardedChangeTest.kt`, `SyncRepositoryE2eTest.kt`, `SyncRepositoryTest.kt`), `diff-tarea.patch` (2.512 líneas en los 17 `owned_paths`), `log.txt`, `evidencia.json` (`commit: b7b187f9adaf428d11c640e5803aebb9a35ee13f`, `base_commit: 889fca97f1bd0f9e3472a4ec5a9b356ab9fb8758`, `supersedes: ["fix-2026-12-23-cambios-descartados"]`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `329966 ms`), `tests.txt` (suma independiente comprobada en las 40 clases: **459 pruebas**, 0 omitidas, 0 fallos, 0 errores; +3 pruebas nuevas en `DiscardedChangeTest`, 28 en total) y `scan.txt` (`2026-12-23 14:49:21`, Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes).
  - Lectura completa en `fuentes/` de `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `Repositories.kt`, `DiscardedChangesDialog.kt`, `DiscardedChangeTest.kt`, `DiscardedChangesDialogTest.kt`, `NewItemFormsRenderTest.kt`, `SyncWorker.kt`, `HANDOFF.md` y `roadmap.md`, más los tramos relevantes de `6.json`, `RecetasApp.kt`, `RecetasViewModel.kt`, `RecipeSaveTest.kt`, `SyncRepositoryTest.kt`, `SyncRepositoryE2eTest.kt`, `FavoriteSyncSequencesTest.kt`, `RecetasViewModelTest.kt` y `RecipeFormScreen.kt`.
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación del APK, las 75 pruebas de fallos inyectados declaradas por el implementador, Semgrep, TruffleHog, `owasp-compliance-checker` (no se emite PASS OWASP automatizado) ni el cálculo local del SHA-256 de `evidencia.json` (se toma el facilitado en el encargo), por la restricción de solo lectura.
  - Según consta en el encargo y `HANDOFF.md:23, 69`: no probado en emulador, móvil real, compilación release ni al actualizar desde la 1.5.0 instalada (Room 4→6). iOS queda fuera de ámbito por decisión del usuario.

**Revisiones pendientes:** ronda 1 de Codex sobre `b7b187f9adaf428d11c640e5803aebb9a35ee13f` (la ronda 1 de Google Antigravity queda completada con veredicto favorable).

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Cierre de la ronda 1 de Antigravity en `fix-2026-12-23-avisos-sin-tope`: **R195** y **R196** quedan resueltos sin introducir hallazgos nuevos ni regresiones; solo persisten las reservas no bloqueantes heredadas y documentadas (**H180** / **R193**, **H182**, **R192**, **R185**, **H173** y la prueba pendiente en móvil real / actualización desde la 1.5.0), por lo que la revisión cierra como **`APROBADA_CON_RESERVAS`**.
