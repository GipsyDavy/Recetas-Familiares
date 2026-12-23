Commit: 57f2e1c3f4156e5d471dbaafa1d280de9e445302
Evidencia-SHA256: acd5fa21dd05b3700efdd9851aae6bd8160e47a3e4c123f4122ae2f8f2b4777e
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión independiente de diseño y riesgo (ronda 1 de 3) de `fix-2026-12-23-favoritos-cruzados` (`aea0fb2a..57f2e1c3`, corrección desde `5d2a2772`, solo Android, sin cambios de servidor ni de contrato, Room 4 → 5). Revisión exclusivamente en lectura sobre los archivos preparados en `C:/tmp/w22/.superpowers/revision-27/`, sin modificar archivos, ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** Los cinco hallazgos de la última ronda de la tarea anterior (**R100**, **R101**, **H100**, **H101** y **H102**) están resueltos y cubiertos por pruebas deterministas y de secuencias. Se identifica un único borde residual de severidad **Baja** (**H110**) en `applyAcks`, sin pérdida de datos ni impacto en aislamiento familiar, que no bloquea la integración y puede ir a una tarea posterior.

---

## Estado de los hallazgos de la última ronda anterior (`5d2a277`)

| ID | Severidad anterior | Estado en `57f2e1c` | Comprobación en código y pruebas |
|---|---|---|---|
| **R100 / H100** | Alta (Codex) / Baja (Antigravity) | **Resuelto** | En `applyPullPage` (`Repositories.kt:895-901, 950-953`), `alreadyMarked` liquida como `(deleted = true, syncVersion = 1L)` toda marca pendiente de una receta cuyo favorito queda activo y confirmado con otro identificador tras `merged(...).map { unmarkedAfterwards(...) }`. Como `mergePulled` devuelve `null` cuando existe una retirada pendiente del mismo identificador y la versión coincide (o en conflicto protegido), una retirada+nueva marca local conserva ambas operaciones (`ConcurrentEditSyncTest.kt:1442-1456`). Cubierto para recetas nunca marcadas y previamente retiradas en `ConcurrentEditSyncTest.kt:1414-1439` y en `FavoriteSyncSequencesTest.kt:54, 206, 412-414` (`MARKED_UNSEEN`, `REMOVED_UNSEEN` y `REMOVED_BY_ANOTHER` con `pending().isNotEmpty()`). Además, `HANDOFF.md:38-39` vuelve a reflejar con precisión el residuo estrecho (solo marcado por primera vez entre descarga previa y subida). |
| **R101 / H101** | Alta (Codex) / Baja (Antigravity) | **Resuelto** | `pushThenPullLocked` (`Repositories.kt:1205-1220`) elimina la consulta suelta `findPendingCreate` fuera de transacción: captura primero `batch = retry ?: readPendingBatch(familyId)` en una única transacción; si `!pulled && batch.favorites.first.isNotEmpty()`, descarga sin el tope de 50 páginas (`MAX_FULL_PULL_PAGES`), marca `pulled = true` y relee `batch`; si no había marcas, envía exactamente ese `batch` sin colar marcas posteriores. Con `pulled` evita además la segunda descarga cuando el lote queda vacío tras la previa o tras un 409. Verificado en `ConcurrentEditSyncTest.kt:1459-1488` (inyectando `toggle` antes de cada una de las 6 primeras transacciones, incluyendo entre `readPendingBatch` y `rememberSent`), `ConcurrentEditSyncTest.kt:1428` (`pulls == 1`) y `SyncRepositoryTest.kt:673-697` (`List(14) { true }`). |
| **H102** | Baja (Antigravity) | **Resuelto** | En `applyPullPage` (`Repositories.kt:906-914`), `notesAsSent` compara primero cada nota pendiente tal como está (`it.contentDigest() == remote.contentDigest()`) y solo usa `it.toSend(deletedRecipes)` cuando no coincide, conservando `pendingNotes.getValue(row.id)` si sigue pendiente. Así consolida una nota ya subida sin repetirla aunque el borrado de su receta se rechace en la misma página o en una página posterior. Verificado para ambos órdenes de paginación en `ConcurrentEditSyncTest.kt:576-603` (`inOnePage` y `noteFirst`). |

Aplazados anteriores que siguen vigentes y bien ubicados: **R92** (listados REST tardíos de recetas/despensa tras cerrar sesión, anterior a esta tarea, asignado al sprint 6.2 en `docs/roadmap.md:25` como R18 y anotado en `HANDOFF.md:43`), **H91** (dos textos desactualizados en `docs/roadmap.md:19, 21`, fuera de `owned_paths`, previsto para el commit de cierre en `HANDOFF.md:43`), **H83 punto 2** (espacios Unicode no corrientes frente a `isBlank()` del servidor en `contentDigest()`), **R55/R66** (coste de consultas con mucho pendiente, sin medición), avisos de conflicto y **R31/R33** (sprint 2.3), e **iOS** (fuera de ámbito por decisión del usuario).

---

## Hallazgos nuevos

### H110 — Baja — Si una persona quita y vuelve a marcar un favorito mientras su subida anterior está en vuelo y el pull posterior falla, la marca nueva queda pendiente junto al favorito confirmado

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1271-1275, 1342-1356`
- **Origen:** **Anterior a esta corrección (ya existía en `5d2a277`, donde tampoco se liquidaban marcas duplicadas en `applyAcks`)**, pero ahora queda asimétrico respecto a `applyPullPage`, que sí aplica `alreadyMarked` (`Repositories.kt:899`).
- **Escenario concreto:**
  1. Servidor y Room conocen un favorito retirado `F (v2, deleted = true)` para `r-1`.
  2. Persona A marca `r-1`: Room crea `G1 (v0, active)`.
  3. A sincroniza (`pushThenPullLocked`): la descarga previa no trae cambios, `rememberSent` anota `(G1, 3L)` y `pushSync` envía `G1`. El servidor restaura `F` a `v3 (active)` y responde `[F (v3, active), G1 (v1, deleted = true)]`.
  4. **Durante el viaje HTTP de `pushSync`** (antes de la transacción de `applyAcks`), A toca dos veces el corazón: quita `G1 (v0, deleted = true)` y crea `G2 (v0, active)`.
  5. `applyAcks` (`Repositories.kt:1347-1356`) comprueba `findAllByRecipeId("r-1", familyId)`, encuentra `[G2]` (no vacío, `unmarkedRecipes` queda vacía) y escribe `F (v3, active)` y `G1 (v1, deleted = true)`. Como `applyAcks` no ejecuta `alreadyMarked`, **`G2 (v0, active)` permanece pendiente en Room junto a `F (v3, active)`**.
  6. En el caso normal, el `pullOnce` inmediato de la línea 1275 descarga `F (v3, active)` y `alreadyMarked` liquida `G2`. Pero si ese pull posterior falla por corte de red (`IOException`) o la corrutina/proceso se detiene al salir de `NonCancellable` (línea 1271), Room queda con `F (v3, active)` y `G2 (v0, active)` pendiente.
  7. Si otra persona B ve `F (v3, active)` y quita el favorito (`F v4, deleted = true`) antes de la siguiente sincronización de A, el reintento de A descarga `F (v4, deleted = true)`, no liquida `G2` (`alreadyMarked` no aplica sobre borrados y `sent_changes` no tiene entrada para `G2`) y sube `G2`, **volviendo a dejar marcada la receta en `F v5`** pese a que `applyAcks` ya había confirmado `F v3`.
- **Propuesta mínima:** En `applyAcks` (`Repositories.kt:1349-1356`), calcular `val favorites = reconcileAcks(...).map { ... }` y añadir `+ favorites.flatMap { alreadyMarked(it, database.favoriteRecipeDao().findPendingCreate(familyId)) }.map { it.copy(deleted = true, syncVersion = 1L) }` en el mismo `upsertAll`, haciendo coherente el tratamiento de `applyAcks` con el de `applyPullPage`.
- **Puede ir a una tarea posterior.** Exige coincidir doble pulsación estrictamente durante el viaje HTTP de `pushSync`, fallo/cierre entre `applyAcks` y el pull posterior, y retirada ajena antes del siguiente reintento; no provoca pérdida de datos ni fuga entre familias.

---

## Valoración de diseño, riesgos y documentación

- **Qué ve y qué conserva cada persona (con red, sin red, respuesta perdida y cambios simultáneos):**
  - *Favoritos:* Con `alreadyMarked` y la lectura transaccional única de `batch`, el ciclo marcar/quitar queda coherente con `SyncService.upsertFavoriteRecipe`. Si otra persona ya marcó la receta, la descarga previa consolida su favorito y liquida la marca local sin empujar nada y con una sola descarga (`ConcurrentEditSyncTest.kt:1414-1439`). Si alguien quita y vuelve a marcar sin subir la retirada, la marca nueva se conserva y sube junto con la retirada (`ConcurrentEditSyncTest.kt:1442-1456`). Si se toca el corazón en cualquier punto de una sincronización en curso, la marca nunca se incluye en un lote sin descarga previa ni se descarta falsamente por una copia vieja (`ConcurrentEditSyncTest.kt:1459-1488`). Las 729 secuencias por cada uno de los 5 estados iniciales (`FavoriteSyncSequencesTest.kt`, ahora con `PUSH_NEVER_ARRIVES`, `MARKED_UNSEEN` y `REMOVED_UNSEEN`) confirman el estado final en móvil, servidor y colas vacías salvo los dos residuos inevitables ya documentados en `HANDOFF.md:38-42` (marca por primera vez entre descarga previa y subida con respuesta perdida y retirada ajena; y marca que nunca llegó, se quitó y otra persona marca después, indistinguible en el servidor). También está documentado el comportamiento anterior de `FavoriteRepository.toggle` (`Repositories.kt:1591-1610`), que invierte el estado actual de Room si una sincronización trae el favorito de otra persona justo en ese instante (`HANDOFF.md:42`).
  - *Notas, recetas, despensa y compra:* `notesAsSent` cierra el único borde abierto de **R91/H102** tanto en una página como en descarga multipágina (`ConcurrentEditSyncTest.kt:576-603`). No se introducen regresiones en formularios (`StockScreens.kt`, `NotesScreens.kt`, `RecetasViewModel.kt:942-966`), fusión campo a campo (`edited`/`asShown`), `baseSyncVersion = 0` en altas, liquidación de contenido de recetas borradas (`settleContentOfDeletedRecipe`, `Daos.kt:57-89`) ni avisos 403.
- **Actualización desde la 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - Sin cambios en esta corrección respecto a `5d2a277`. `MIGRATION_4_5` (`AppContainer.kt:102, 129-133`), `SentChangeEntity` (`Entities.kt:155-156`), `RecetasDatabase` (`RecetasDatabase.kt:18-21, 36`) y `5.json` (`diff-tarea.patch:1-810`) coinciden exactamente en tabla, columnas, nulabilidad y clave primaria compuesta `(id, resultVersion, content)` sin tocar tablas previas. `UpgradeSyncTest.kt:199-213` valida la migración desde `4.json` conservando pendientes y protegiendo ediciones posteriores a respuestas perdidas. Límites declarados en `HANDOFF.md:44-45, 49`: no cubre respuestas ya perdidas bajo la 1.5.0 (que no tenía `sent_changes`), no se ha probado sobre una 1.5.0 instalada real, y una vez publicada con Room 5 volver atrás exige una versión posterior con Room ≥ 5.
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - Sin regresiones. `sent_changes` solo guarda `(id, resultVersion, sha256, familyId)` sin texto claro adicional y toda lectura/limpieza filtra por `familyId` (`Daos.kt:405-431`). Se vacía con `database.clearAllTables()` en `logout()`, `deleteAccount()`, cambio/reinicio de servidor con sesión abierta y cambio de usuario o servidor en `login()`, precedido por `sessionStore.invalidateCache()` y protegido por `pendingWipe` (`RecetasViewModel.kt:248-256, 306-312, 331-368`, `Repositories.kt:374-384`). Todas las lecturas/escrituras de `SyncRepository` verifican `isCurrent(session)` o `acceptsAcks(session)` dentro de la transacción. En `pushThenPullLocked`, si `pullOnce` detecta cambio de sesión devuelve `false` y aborta antes de releer o empujar (`Repositories.kt:1212`). **R92** sigue siendo anterior y aplazado al sprint 6.2.
- **Proporcionalidad:**
  - La corrección de esta tarea es muy acotada y proporcionada (+24 / -12 líneas en `Repositories.kt`), reutiliza el diseño existente sin añadir tablas, endpoints ni cambios de contrato, elimina una consulta fuera de transacción y evita una segunda descarga vacía cuando `alreadyMarked` o `settledMarks` vacían el lote.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` describe fielmente el código de `57f2e1c`, los tres arreglos (R100/H100, R101/H101, H102), las 393 pruebas, las 36/40 mutaciones detectadas (las 4 sin cambio observable comprobadas lógicamente como equivalentes en el estado final), la prueba de emulador de `02c28a5`, los residuos conocidos (incluidos los dos nuevos de favoritos) y el estado de autorizaciones del usuario.
  - En `docs/roadmap.md:19, 21` persisten las dos menciones desactualizadas de **H91** (sprints 2.4 y 3.2), fuera de `owned_paths` y ya anotadas en `HANDOFF.md:43` para el commit de cierre.

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Ningún hallazgo.
- **Puede ir a una tarea posterior (o cierre documental):**
  - **H110 (Baja):** liquidar también marcas duplicadas pendientes mediante `alreadyMarked` dentro de `applyAcks` (`Repositories.kt:1349-1356`).
  - **H91 (Baja, anterior):** actualizar `docs/roadmap.md:19, 21` en el commit de cierre.
  - Aplazados ya anotados: **R92** y cierre/cambio de familia con pendientes (sprint 6.2), **H83 punto 2** (espacios Unicode en `contentDigest()`), **R55/R66** (coste con mucho pendiente, sin medición), avisos de conflicto y **R31/R33** (sprint 2.3), e **iOS** (fuera de ámbito por decisión del usuario).
- **Decisiones reservadas al usuario:** subir a remoto, abrir PR, fusionar en `main` y desplegar requieren nueva orden expresa del usuario una vez completadas ambas revisiones favorables.

---

## Validación

- **Ejecutada (inspección exclusivamente en lectura sobre `C:/tmp/w22/.superpowers/revision-27/`, sin ejecutar comandos):**
  - Lectura íntegra de `diff-correccion.patch` (524 líneas, cambio `5d2a277..57f2e1c`), revisión del rango completo en `diff-tarea.patch` (esquema `5.json`, `AppContainer.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `RecetasApi.kt`, `ApiDtos.kt`, `Repositories.kt`), `log.txt`, informes de la ronda 3 anterior (`anterior-codex.md`, `anterior-antigravity.md`), `evidencia.json` (`commit: 57f2e1c3f4156e5d471dbaafa1d280de9e445302`, `base_commit: aea0fb2afa9ba433e1673e4e442d965d8375f9cc`, 21 rutas Android en `owned_paths`, `supersedes: ["fix-2026-12-23-cambios-perdidos-altas", "fix-2026-12-23-cambios-perdidos-sync"]`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `114409 ms`), `tests.txt` (suma independiente comprobada: **393 pruebas** en **36 clases**, 0 omitidas/fallos/errores), `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes) y las fuentes completas aportadas (`Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `StockScreens.kt`, `NotesScreens.kt`, `ShoppingEditors.kt`, `SyncService.java`, `HANDOFF.md`, `roadmap.md`, `ConcurrentEditSyncTest.kt`, `FavoriteSyncSequencesTest.kt`, `FavoriteAndNoteRepositoryOfflineTest.kt`, `StockRepositoryOfflineTest.kt`, `RecipeSaveTest.kt`, `SyncRepositoryE2eTest.kt`, `SyncRepositoryTest.kt`, `UpgradeSyncTest.kt`, `RecetasViewModelTest.kt`).
  - Comprobación analítica de las cuatro mutaciones declaradas sin efecto observable en el encargo (`>=` por `>` en `settledMarks`, marcas borradas en `settledMarks`/`alreadyMarked` y favorito vivo en `unmarkedAfterwards`), consistente con las invariantes del servidor y de `applyPullPage`.
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación de APK, mutaciones (36/40 declaradas por el implementador), Semgrep, TruffleHog, `owasp-compliance-checker` ni el cálculo local del SHA-256 de `evidencia.json` (se toma el proporcionado en el encargo), por la restricción de solo lectura de esta revisión. No se emite declaración propia de cumplimiento OWASP.
  - Según declara `HANDOFF.md:32-34, 49`: la prueba en emulador API 33 contra servidor y base de pruebas corresponde a `02c28a5` y no se ha repetido sobre `57f2e1c`; tampoco se ha probado en móvil real, compilación release ni actualización sobre una instalación real de la 1.5.0.
  - iOS queda fuera de ámbito por decisión expresa del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

R100, R101 y H100–H102 quedan resueltos y verificados; solo se añade un borde de severidad Baja (**H110**) que no impide aprobar (`APROBADA_CON_RESERVAS`). Pendiente la ronda 1 de Codex y, con ambas revisiones favorables, el permiso expreso del usuario para subir, abrir PR y fusionar.
