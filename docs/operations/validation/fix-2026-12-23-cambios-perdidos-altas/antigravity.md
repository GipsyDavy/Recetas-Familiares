Commit: f2431e45a37d61ceee431659ce4f0f265d66dab4
Evidencia-SHA256: 75c46dbcd9bc13d0564613bd0cfeb9f50b471b5be1d92b41730a6be2d4550ee3
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión de diseño y riesgo (ronda 2 de 3) de `fix-2026-12-23-cambios-perdidos-altas` (`aea0fb2a..f2431e45`, corrección desde ronda 1 `02c28a5d`, solo Android, Room 4 → 5). Revisión exclusivamente en lectura sobre los archivos preparados en `.superpowers/revision-25/`, sin modificar archivos, sin ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** Todos los hallazgos bloqueantes y medios de la ronda 1 (**H80**, **H81**, **R80**, **R81**, **R82** y **R83**) y casi todos los leves (**R84**, **H82** en código y `HANDOFF.md`, **H83** punto 1) quedan resueltos y cubiertos por pruebas. Solo quedan dos observaciones de severidad **Baja** (**H90** y **H91**), que no impiden integrar y pueden atenderse en una tarea posterior.

---

## Estado de los hallazgos de la ronda 1

| ID | Severidad (ronda 1) | Estado en `f2431e4` | Comprobación en código y pruebas |
|---|---|---|---|
| **H80 / R80** | Alta | **Resuelto** | `pushRequestFor` (`Repositories.kt:1148-1152`) usa `pushBaseVersionOrNew(it.syncVersion)` en altas y borrados de favoritos (`baseSyncVersion = 0L` para lo creado aquí); `mergePulled` (`Repositories.kt:235`) elimina la excepción `local is FavoriteRecipeEntity`, así que un favorito local `v0` con el mismo identificador solo se reasienta sobre `v1`; `unmarkedAfterwards` (`Repositories.kt:917`) exige `it.id != remote.id`. Verificado en `ConcurrentEditSyncTest.kt:563-586, 1170-1210` y en `FavoriteSyncSequencesTest.kt:103-104, 147-150, 223-227` (343 secuencias por estado inicial con otra persona volviendo a marcar). Véase el borde residual de otro identificador en **H90**. |
| **R81** | Alta | **Resuelto** | `RecipeIngredientDao.findUnconfirmed` (`Daos.kt:72-78`) y `RecipeStepDao.findUnconfirmed` (`Daos.kt:120-126`) incluyen los pendientes de recetas borradas localmente (filtrados por `r.familyId = :familyId`) y se usan en `applyPullPage` (`Repositories.kt:879-880`), mientras `readPendingBatch` (`Repositories.kt:1059-1060`) mantiene `findPending` (sin subir contenido de recetas borradas) y `settleContentOfDeletedRecipe` (`Repositories.kt:889`) limpia al confirmar el borrado. Verificado en `RecipeSaveTest.kt:436-458` en página única, multipágina, incremental y desde el principio. |
| **H81 / R84** | Media / Baja | **Resuelto** | `mergePulled` (`Repositories.kt:233-234`) liquida directamente `remote` cuando `base == null && !local.deleted && local.contentDigest() == remote.contentDigest()`. Un alta intacta de compra (o de cualquier otra entidad) cuya respuesta se perdió queda en `v1` sin escritura redundante a `v2` que provoque 409 sobre tachados o ediciones sin red de otra persona. Verificado en `ConcurrentEditSyncTest.kt:602-622`. |
| **R82** | Media | **Resuelto** | `edited(shown, typed, current)` (`Repositories.kt:139-140`) y `asShown(shown, typed)` (`Repositories.kt:143`, aplicado en `RecipeRepository.saveContent` `:630-631, 645`) no consideran cambio la diferencia que produce `cleaned(shown)` (como quitar `U+00A0` en los extremos). Verificado en `ConcurrentEditSyncTest.kt:733-756` para despensa, notas, recetas, ingredientes y pasos. |
| **R83** | Media | **Resuelto** | `ShoppingListRepository.renameList` (`Repositories.kt:1435-1440`) aplica `edited(list.name, cleanName, current.name)` y omite `upsertAll` si el nombre no cambia. Verificado en `ConcurrentEditSyncTest.kt:720-730`. |
| **H82** | Baja | **Resuelto en código y `HANDOFF.md`; bien aplazado en `docs/roadmap.md`** | `renameList` corregido (ver **R83**). `HANDOFF.md:24, 36, 46-47` retira la justificación obsoleta sobre favoritos y precisa el residuo real de actualizar desde la 1.5.0 (respuesta perdida de una edición o de un alta enviada más de una vez antes de subir a Room 5). El desfase documental heredado en `docs/roadmap.md:19, 22` (**H70**) sigue fuera de `owned_paths` (seguimiento en **H91**). |
| **H83** | Baja | **Punto 1 resuelto; punto 2 bien aplazado** | **Punto 1:** `applyPullPage` (`Repositories.kt:899-900`) ejecuta `detachFromDeletedRecipes(familyId)` tras guardar recetas confirmadas y antes de leer `pendingNotes`, evitando la subida redundante de la nota tras perder la respuesta (`ConcurrentEditSyncTest.kt:481-502` comprueba `pushed.size == 2` y `syncVersion == 4L`; además `:505-514` cubre el alta `v0` sobre receta ya borrada). **Punto 2:** la discrepancia de espacios Unicode en blanco como `U+3000` en `contentDigest()` (`Repositories.kt:184`) frente a `isBlank()` de Java (`SyncService.java:1239`) queda bien aplazada: los formularios Android ya limpian con `cleaned()`, y el peor efecto en un caso muy raro es que gane el servidor. |
| **R66** | Baja | **Bien aplazado** | Coste de consultas con mucho pendiente sin medición que justifique añadir índices ni alterar el esquema para volumen familiar; declarado en `HANDOFF.md:50`. |

---

## Hallazgos nuevos

### H90 — Baja — Volver a marcar un favorito que ya había existido, perder la respuesta y que otra persona lo quite antes del reintento lo vuelve a marcar

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:894-897, 949-956, 1572-1576`
  - Contraste servidor (sin cambios en esta tarea): `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:900-905, 929-940`
  - Documentación: `HANDOFF.md:45`
- **Origen:** **Anterior en su causa raíz** (el servidor mantiene una única fila de favorito por receta y no persiste el identificador descartado cuando restaura uno anterior; `FavoriteRepository.toggle` genera un UUID nuevo al volver a marcar para no fallar por versión vieja). Al pasar el marcado con red por la cola de Room en esta tarea, la ventana con respuesta perdida pasa a cubrir también marcados con conexión; **R80/H80** cierra los casos de mismo identificador y de retirada, pero `baseSyncVersion = 0` no actúa cuando el servidor recupera otro identificador (`sameRecipe`).
- **Escenario concreto:**
  1. Una receta `r-1` ya fue favorita antes y se quitó: tanto el servidor como Room tienen `f-1 (v2, deleted = true)`.
  2. Persona A vuelve a marcar `r-1`: Room crea `f-2 (v0, deleted = false)`.
  3. A intenta subir `f-2 (baseSyncVersion = 0, deleted = false)`. El servidor (`SyncService.java:900, 929-939`) no encuentra `f-2` por id, localiza `f-1 (v2, deleted = true)` por receta, lo restaura a **`f-1 (v3, deleted = false)`** y devuelve `[f-1 (v3), f-2 (descartado)]`. **La respuesta se pierde.**
  4. Antes del reintento de A, Persona B sincroniza `f-1 (v3)` y **quita el favorito**: el servidor deja `f-1 (v4, deleted = true)`.
  5. A sincroniza de nuevo (incluso tras una descarga previa que actualice `f-1` a `v4, deleted = true`, pues `f-2` sigue activo en Room con distinto id): el reenvío de `f-2 (baseSyncVersion = 0, deleted = false)` vuelve a no encontrar `existing`, encuentra `sameRecipe = f-1 (v4, deleted = true)` y **restaura `f-1` a `v5 (deleted = false)`**, deshaciendo la retirada de B.
- **Propuesta mínima:** No requiere cambios para aprobar (requiere favorito previamente borrado + respuesta perdida al volver a marcar + retirada ajena antes del reintento, sin pérdida de datos reales y no distinguible sin ampliar el contrato del servidor con un identificador de operación o de fila recuperada). Basta documentarlo junto al residuo de favoritos en `HANDOFF.md` o evaluarlo si en el futuro se añade identificador de operación al protocolo de sincronización.
- **Puede ir a una tarea posterior.**

### H91 — Baja — Desfase menor de texto en `docs/roadmap.md` respecto a lo ya cubierto por el sprint 2.2

- **Ubicación:**
  - `docs/roadmap.md:19, 22` (fuera de `owned_paths` de esta tarea; seguimiento de **H70** y **H82**)
- **Origen:** Anterior a esta tarea (`docs/roadmap.md` no forma parte de `owned_paths`).
- **Escenario concreto:**
  - `docs/roadmap.md:19` (sprint 2.4) sigue diciendo «**Antes de la próxima versión de Android**, que solo sube recetas así», cuando con el sprint 2.2 Android también sube despensa, notas y favoritos únicamente por sincronización.
  - `docs/roadmap.md:22` (sprint 3.2) mantiene «no cerrar los formularios antes de guardar (el de recetas ya lo hace desde el 2.1)», cuando `StockScreens.kt:113-122`, `NotesScreens.kt:99-108` y `RecetasViewModel.kt:1001-1019` ya mantienen abiertos los formularios de despensa y notas si el guardado falla.
- **Propuesta mínima:** Actualizar ambas menciones en `docs/roadmap.md` en un commit documental `Task: L` al cerrar el sprint 2.2 o al abrir el sprint 2.3/3.2.
- **Puede ir a una tarea posterior.**

---

## Valoración de diseño, riesgos y documentación

- **Qué ve y qué conserva cada persona (con red, sin red, respuesta perdida y cambios simultáneos):**
  - *Recetas, ingredientes y pasos:* Guardado transaccional en Room + subida por sincronización con `baseSyncVersion = 0` en altas y fusión campo a campo/fila a fila en formularios. Con **R81** corregido, un borrado local de receta rechazado por `409` ya no pisa ingredientes ni pasos editados localmente que nadie tocó en el servidor, independientemente de la paginación o del cursor; cuando el borrado sí se confirma, `settleContentOfDeletedRecipe` retira el contenido local para que no reaparezca en las sugerencias de compra.
  - *Despensa, notas y lista de la compra:* Una sola vía offline-first con validación previa a los límites del servidor y formularios que permanecen abiertos ante fallo o borrado concurrente (`DELETED_MEANWHILE`). Con **R82**, **R83** y **R84/H81** corregidos, abrir y guardar sin cambios (incluido `renameList` y textos con `U+00A0` del servidor) no genera escrituras fantasma ni pisa cambios ajenos, y un alta intacta cuya respuesta se perdió no avanza el servidor a `v2`. Las notas asociadas a recetas borradas conservan su vínculo si el borrado local se rechaza (**R71**) y se separan limpiamente al confirmarse el borrado, tanto en ACKs como en descargas (**H83**).
  - *Favoritos:* Con **R80/H80** resuelto, marcar y quitar con el mismo identificador protege cualquier marca posterior de otra persona (`v3`) tanto en subida directa como tras descarga o conflicto, y `unmarkedAfterwards` resuelve el caso de identificador distinto priorizando la versión esperada sobre el reloj. Solo subsiste el borde acotado de **H90** y el residuo declarado de reloj cuando el servidor recupera un favorito que el teléfono no conocía.
  - *Permisos (`MEMBER`):* Mensajes claros (`FORBIDDEN_*`) y descarga sin bloqueo ante `403` intactos.
- **Actualización desde la 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - `MIGRATION_4_5` (`AppContainer.kt:102, 129-133`) es estrictamente aditiva y coincide exactamente con `SentChangeEntity` (`Entities.kt:155-156`), `RecetasDatabase` (`RecetasDatabase.kt:18-20`) y el esquema exportado `5.json:761-805`. Conserva lo pendiente de la 1.5.0 y encadena `3 → 4 → 5` desde la 1.4.1 (`UpgradeSyncTest.kt:199-234`).
  - Vuelta atrás: antes de publicar una versión con Room 5 basta revertir en Git; una vez publicada en móviles de la familia, exige una versión posterior manteniendo Room ≥ 5 (`HANDOFF.md:52`).
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - `sent_changes` solo almacena `(id, resultVersion, sha256, familyId)`, sin texto claro adicional sobre la caché Room existente; `findAll` y `forgetSettled` (`Daos.kt:415-431`) filtran por `familyId`, sin fugas entre familias del mismo usuario.
  - Al formar parte de `RecetasDatabase`, `database.clearAllTables()` (`AppContainer.kt:78`, `RecetasViewModel.kt:238-246`) la vacía en cierre de sesión, borrado de cuenta, cambio de servidor con sesión abierta y cambio de usuario o servidor al iniciar sesión, protegida por `pendingWipe`, `invalidateCache()` y las comprobaciones transaccionales `isCurrent`/`acceptsAcks` en `rememberSent`, `forget` y `applyPullPage`. El tratamiento de pendientes al salir/cambiar de sesión sigue en el sprint 6.2.
- **Proporcionalidad:**
  - La ronda 2 simplifica el diseño en lugar de complicarlo: elimina la excepción asimétrica de favoritos en `mergePulled` y `pushRequestFor`, unifica el reconocimiento de altas intactas para la compra y el resto de entidades, y resuelve **R81** con dos consultas DAO mínimas (`findUnconfirmed`). Todo sin tocar backend ni contratos.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` refleja fielmente lo implementado, las cifras reales (`381` pruebas, `0` fallos, 50/51 mutaciones, prueba de emulador sobre `02c28a5` no repetida en `f2431e4`) y todos los residuos relevantes. En `docs/roadmap.md` solo queda el desfase menor de texto ya señalado en **H91** (fuera de `owned_paths`).

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Ningún hallazgo.
- **Puede ir a una tarea posterior:**
  - **H90 (Baja):** re-marcado de un favorito previamente borrado cuya respuesta se pierde antes de una retirada ajena (documentable como residuo o resoluble si se amplía el protocolo de sincronización).
  - **H91 (Baja):** actualizar los dos textos desfasados de `docs/roadmap.md:19, 22` (fuera de `owned_paths`).
  - Aplazados ya declarados: punto 2 de **H83** (espacios Unicode no corrientes en `contentDigest()`), **R55/R66** (coste con mucho pendiente, sin medición), avisos de conflicto y **R31/R33** (sprint 2.3), cierre/cambio de sesión con pendientes (sprint 6.2) e iOS (excluido por decisión del usuario).

---

## Validación

- **Ejecutada (inspección en solo lectura sobre `.superpowers/revision-25/`, sin ejecutar comandos):**
  - Revisión íntegra de `diff-correccion.patch` (548 líneas, cambio `02c28a5..f2431e4`), las partes de producción, UI y esquema de `diff-tarea.patch` (`aea0fb2..f2431e4`), `log.txt`, informes de ronda 1 (`anterior-codex.md`, `anterior-antigravity.md`), `evidencia.json` (`f2431e45a37d61ceee431659ce4f0f265d66dab4`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, 157.452 ms, 21 rutas en `owned_paths`, `supersedes: ["fix-2026-12-23-cambios-perdidos-sync"]`), `tests.txt` (suma independiente comprobada: **381 pruebas** en 34 clases, 0 omitidas/fallos/errores), `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes) y las fuentes aportadas (`Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `StockScreens.kt`, `NotesScreens.kt`, `ShoppingEditors.kt`, `SyncService.java`, `HANDOFF.md`, `roadmap.md` y pruebas de sincronización/actualización).
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación de APK, mutaciones, Semgrep/TruffleHog ni `owasp-compliance-checker`, ni ha recalculado localmente el SHA-256 de `evidencia.json` (se toma el del encargo).
  - Según lo declarado en `HANDOFF.md:41, 52`: la prueba en emulador API 33 contra servidor y base reales se ejecutó sobre `02c28a5` (ronda 1) y no se ha repetido sobre `f2431e4`; tampoco se ha probado en móvil real, compilación release ni actualización sobre una instalación real de la 1.5.0.
  - No se ha inspeccionado `RecipeInput.kt` (no incluido en `fuentes/`).
  - iOS excluido por decisión expresa del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Todos los hallazgos bloqueantes y medios de la ronda 1 (**H80**, **H81**, **R80**–**R84**) están resueltos y cubiertos por pruebas; con **H90** y **H91** (ambos Baja) aplazables sin riesgo relevante, la revisión de diseño y riesgo queda favorable (`APROBADA_CON_RESERVAS`). Queda pendiente la ronda 2 de Codex para el cierre de la tarea.
