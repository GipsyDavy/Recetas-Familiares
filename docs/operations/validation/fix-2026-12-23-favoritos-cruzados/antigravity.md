Commit: a57d06969bc5ba0a517f6cf68d6a4d4722d18237
Evidencia-SHA256: f6c230e2909a7c50797d5f4781ecb3d9097c8d734a279f77795d77cda5d655fb
Veredicto: APROBADA

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión independiente de diseño y riesgo (ronda 2 de 3) de `fix-2026-12-23-favoritos-cruzados` (`aea0fb2a..a57d0696`, corrección desde `57f2e1c3`, solo Android, sin cambios de servidor ni de contrato, Room 4 → 5). Revisión exclusivamente en lectura sobre `C:/tmp/w22/.superpowers/revision-28/`, sin modificar archivos, ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** Los dos hallazgos de código y pruebas de la ronda 1 que correspondían a esta tarea (**R110/H110** y **R111**) quedan resueltos de forma limpia y proporcionada; los dos hallazgos anteriores a la tarea (**R112** y **R113**) están correctamente diferenciados y aplazados. No se identifican hallazgos nuevos (**H120+**).

---

## Estado de los hallazgos de la ronda 1 (`57f2e1c`)

| ID | Severidad (ronda 1) | Origen | Estado en `a57d069` | Comprobación directa en código y pruebas |
|---|---|---|---|---|
| **R110 / H110** | Alta (Codex) / Baja (Antigravity) | Heredado de la reconciliación de ACK, dejado abierto por la primera corrección de R100 | **Resuelto** | `Repositories.kt:953-958` unifica la regla en `marksSatisfiedBy(remote, pending)` y `discarded(mark)`. En `applyAcks` (`Repositories.kt:1370-1382`), dentro de la misma transacción de Room, lee `pendingMarks = findPendingCreate(familyId)`, separa con `marksSatisfiedBy` los ACK activos que ya satisfacen una marca pendiente con otro identificador (`alreadyMarked`) antes de `reconcileAcks`, guarda `alreadyMarked` tal cual y liquida esas marcas con `discarded` (`deleted = true, syncVersion = 1L`). Al decidir antes de `reconcileAcks`, cubre tanto el favorito previo recuperado por el servidor (`known = true`) como el creado aquí y quitado+vuelto a marcar durante la subida (`known = false`). Verificado en `ConcurrentEditSyncTest.kt:1520-1548` y en `FavoriteSyncSequencesTest.kt:49, 108, 131, 196-205, 220, 239-240` (1.331 secuencias × 5 estados iniciales = 6.655 combinaciones, incluyendo fallo del último pull y doble toque durante la subida). |
| **R111** | Media (Codex) | Introducido en las pruebas de esta tarea | **Resuelto** | `ConcurrentEditSyncTest.kt:1480-1514` elimina el fallback posterior `if (transactions < moment)` y comprueba explícitamente los dos regímenes reales: sin otra marca pendiente (`anotherMark = false`, exactamente 2 transacciones) y con otra marca en `"r-2"` que dispara la descarga previa (`anotherMark = true`, exactamente 4 transacciones). Verifica `transactions >= moment` en cada iteración y `transactions == moments` en la última, junto al estado final de ambas recetas y `hasPending() == false`. |
| **R112** | Media (Codex) | Anterior a esta tarea (ya en `aea0fb2`, sprint 2.1) | **Bien aplazado** | En `Repositories.kt:619-646` y `296-333`, modificar un campo de un ingrediente sigue reescribiendo el resto de sus campos (incluida `note`, no editable en el formulario) con los valores cargados al abrirlo. No es regresión de esta rama; el aplazamiento al sprint 2.3 es coherente y está anotado en `HANDOFF.md:56`. Conviene trasladarlo a `docs/roadmap.md` en el commit de cierre para que no se pierda al rotar `HANDOFF.md`. |
| **R113** | Alta (Codex) | Anterior a esta tarea (ya en `aea0fb2`) | **Bien aplazado a tarea H prioritaria propia** | `StockScreens.kt:94-95, 111-116`, `NotesScreens.kt:80-81, 98-103`, `RecetasViewModel.kt:405-425, 1013-1018, 1067-1068` y `Repositories.kt:699-709, 1639-1648` siguen leyendo `sessionStore.familyId` al guardar un alta de despensa o nota, sin capturar el propietario al abrir el formulario como hace `RecipeRepository.newRecipeOwner()` (`Repositories.kt:568-588`). Esta tarea no lo introduce ni amplía su superficie respecto a `aea0fb2` (ediciones y borrados comprueban `familyId` de la entidad, y `ShoppingListRepository.addItem` valida `liveList(listId, familyId)`). Por ser riesgo de aislamiento familiar con ámbito propio de UI/ViewModel/repositorios, es acertado aislarlo en una tarea H independiente justo tras el sprint 2.2, **antes de compilar la próxima versión de Android**, y registrarlo en `docs/roadmap.md` al cerrar. |

Siguen resueltos sin regresión los cinco hallazgos de la tarea sustituida (`R100/H100`, `R101/H101` y `H102`), y siguen vigentes los aplazamientos anteriores ya documentados: **R92** (listados REST tardíos tras cerrar sesión, sprint 6.2), **H91** (dos textos de `docs/roadmap.md:19, 21`, fuera de `owned_paths`, para el commit de cierre), **H83 punto 2** (espacios Unicode frente a `isBlank()` en `contentDigest()`), **R55/R66** (coste con mucho pendiente, sin medición), avisos de conflicto y **R31/R33** (sprint 2.3), e **iOS** (fuera de ámbito por decisión del usuario).

---

## Hallazgos nuevos (desde H120)

Ninguno.

---

## Revisión del cambio de comportamiento en favoritos y valoración de diseño y riesgo

- **Cambio de comportamiento (`marksSatisfiedBy` antes de `mergePulled` en `applyPullPage`, `Repositories.kt:895-901`):**
  - *Caso 1 — Quitar y volver a marcar sin red cuando la descarga devuelve el favorito todavía activo:* antes se mantenían pendientes la retirada y la marca nueva y subían las dos; ahora `marksSatisfiedBy` conserva el favorito activo del servidor y descarta la marca local, sin subir nada (`ConcurrentEditSyncTest.kt:1442-1458`). El cambio es correcto y más seguro para la familia: un favorito no tiene campos editables ni enciende avisos de actividad (`SyncService.java:309-313`), y la app solo observa la presencia booleana por receta (`FavoriteRepository.isFavorite`, `Repositories.kt:1605`). Quitar y volver a marcar sin red equivale a dejarlo marcado; evitar una subida redundante evita saltos de versión y conflictos 409 innecesarios y garantiza que, si otra persona lo quita justo después, quede quitado.
  - *Caso 2 — Si otra persona quitó el favorito en el servidor antes de la descarga:* el servidor devuelve `deleted = true`, `marksSatisfiedBy` devuelve vacío, la retirada local choca con 409, la recuperación deja el borrado remoto y la marca nueva sube en el reintento, prevaleciendo la intención local de dejarlo marcado.
  - *Caso 3 — Si la descarga incremental no devuelve el favorito (nadie lo tocó en el servidor):* suben la retirada y la marca nueva (`ConcurrentEditSyncTest.kt:1461-1474`), y si se pierde la respuesta de esa subida, `remarkedFavorites` (`Repositories.kt:989-995`) anotó `version + 2`, por lo que `settledMarks` liquida la marca si otra persona quita después el favorito.
  - *Orden en `upsertAll` de `applyAcks` (`Repositories.kt:1381-1382`):* cuando el servidor recupera un favorito previo y devuelve también la marca descartada del cliente (`syncVersion = 1L, deleted = true`), dicha marca aparece en `favorites` (con la marca de tiempo del servidor) y en `alreadyMarked.flatMap(...).map(::discarded)` (con la local). Ambas comparten clave primaria, `deleted = true` y `syncVersion = 1L`, y ninguno de los lectores de favoritos descartados usa `updatedAt` ni `recipeTitle`, por lo que no produce ningún efecto observable.
- **Qué ve y qué conserva cada persona (con red, sin red, respuesta perdida y cambios simultáneos):**
  - Favoritos, notas, recetas, ingredientes, pasos, despensa y listas de la compra quedan coherentes en todos los caminos comprobados, sin regresiones respecto a la ronda 1. No reaparecen ingredientes ni pasos de recetas borradas ni contenido sustituido por el servidor (`Daos.kt:57-62`, `Repositories.kt:998-1001, 1321-1336`). Los residuos inevitables sin cambio de contrato siguen acotados y declarados en `HANDOFF.md:36-49`.
- **Actualización desde la 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - Sin cambios en esta ronda. `MIGRATION_4_5` (`AppContainer.kt:102, 128-133`), `SentChangeEntity` (`Entities.kt:155-156`), `RecetasDatabase` (`RecetasDatabase.kt:18-21, 36`) y `5.json` coinciden exactamente sin alterar las tablas existentes. `UpgradeSyncTest.kt:199-213` valida la conservación de pendientes desde esquema 4. Límites declarados: no hay registro histórico de respuestas ya perdidas bajo la 1.5.0, no se ha probado sobre una 1.5.0 instalada real, y una vez publicada con Room 5 volver atrás exige una versión posterior con Room ≥ 5.
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - Sin cambios ni regresiones. `sent_changes` solo almacena `(id, resultVersion, sha256, familyId)` sin texto claro adicional y toda consulta y purga filtra por `familyId` (`Daos.kt:405-431`). Se vacía con `database.clearAllTables()` tras `sessionStore.invalidateCache()` y bajo `pendingWipe` en `logout()`, `deleteAccount()`, cambio o reinicio de servidor con sesión abierta y cambio de usuario o servidor en `login()` (`RecetasViewModel.kt:238-256, 305-312, 330-371`, `Repositories.kt:372-383`). En `applyAcks`, `pendingMarks` filtra por el `familyId` de la sesión activa comprobada dentro de la transacción (`acceptsAcks(session)`).
- **Proporcionalidad:**
  - La corrección de la ronda 2 es muy acotada (`+21 / -12` líneas en `Repositories.kt`), unifica `applyPullPage` y `applyAcks` bajo una sola regla (`marksSatisfiedBy` + `discarded`), no añade tablas, endpoints ni cambios de contrato, y cierra el único fallo abierto de la ronda 1.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` refleja con exactitud el código de `a57d069`, el cambio de comportamiento en quitar y volver a marcar sin red (`HANDOFF.md:53-54`), las 395 pruebas, las 28/31 mutaciones, los residuos conocidos, el estado de R110–R113 y H110, y las autorizaciones vigentes del usuario. Como matiz menor de redacción (no hallazgo), `HANDOFF.md:32` menciona «código de la ronda 1 (`02c28a5`)» sin aclarar explícitamente «de la tarea anterior», aunque el SHA lo desambigua.
  - En `docs/roadmap.md:19, 21` (fuera de `owned_paths`) siguen pendientes los dos textos de **H91**, previstos para el commit de cierre; en ese mismo cierre conviene incorporar también **R112** (sprint 2.3) y **R113** (tarea H propia tras el 2.2) para que no dependan solo de `HANDOFF.md`.

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Nada.
- **Seguimiento posterior (fuera de esta tarea):**
  - **Commit de cierre (fuera de `owned_paths`):** actualizar `docs/roadmap.md:19, 21` (**H91**) y anotar **R112** y **R113**.
  - **Tarea H prioritaria tras el sprint 2.2 (antes de publicar la próxima versión de Android):** corregir **R113** (capturar familia/usuario/generación al abrir los formularios de alta de despensa y notas).
  - **Sprints posteriores ya previstos:** **R112**, avisos de conflicto y **R31/R33** (sprint 2.3); **R92** y cierre/cambio de familia con pendientes (sprint 6.2); **H83 punto 2** y **R55/R66** (sin sprint); **iOS** (fuera de ámbito por decisión del usuario).
- **Decisiones reservadas al usuario:** subir a remoto, abrir PR, fusionar en `main` y desplegar requieren nueva orden expresa del usuario una vez completada también la ronda 2 favorable de Codex.

---

## Validación

- **Ejecutada (inspección exclusivamente en lectura sobre `C:/tmp/w22/.superpowers/revision-28/`, sin ejecutar comandos):**
  - Lectura íntegra de `diff-correccion.patch` (`57f2e1c..a57d069`, 291 líneas), `anterior-codex.md`, `anterior-antigravity.md`, `log.txt`, `evidencia.json` (`commit: a57d06969bc5ba0a517f6cf68d6a4d4722d18237`, `base_commit: aea0fb2afa9ba433e1673e4e442d965d8375f9cc`, 21 rutas Android en `owned_paths`, `supersedes: ["fix-2026-12-23-cambios-perdidos-altas", "fix-2026-12-23-cambios-perdidos-sync"]`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `137757 ms`), `tests.txt` (suma independiente comprobada sobre las 36 clases: **395 pruebas**, 0 omitidas/fallos/errores; `ConcurrentEditSyncTest` pasa de 78 a 80 pruebas), `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes) y la parte de producción y esquema `5.json` en `diff-tarea.patch`.
  - Lectura de las fuentes completas relevantes en `fuentes/`: `Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `StockScreens.kt`, `NotesScreens.kt`, `ShoppingEditors.kt`, `SyncService.java`, `HANDOFF.md`, `roadmap.md`, `FavoriteSyncSequencesTest.kt`, `ConcurrentEditSyncTest.kt`, `UpgradeSyncTest.kt`, `FavoriteAndNoteRepositoryOfflineTest.kt`, `StockRepositoryOfflineTest.kt`, `RecipeSaveTest.kt`, `SyncRepositoryE2eTest.kt`, `SyncRepositoryTest.kt` y `RecetasViewModelTest.kt`.
  - Comprobación analítica de las tres mutaciones declaradas sin efecto observable (`>=` por `>` en `settledMarks`, marcas quitadas en `settledMarks` y favorito vivo pendiente en `unmarkedAfterwards`), coherentes con las invariantes del servidor, `marksSatisfiedBy` y `findAllByRecipeId`.
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación de APK, mutaciones (28/31 declaradas por el implementador), Semgrep, TruffleHog, `owasp-compliance-checker` ni el cálculo local del SHA-256 de `evidencia.json` (se toma el proporcionado en el encargo), por la restricción de solo lectura de esta revisión. No se emite declaración propia de cumplimiento OWASP.
  - Según declara `HANDOFF.md:32-34, 49`: la prueba en emulador API 33 contra servidor y base de pruebas corresponde a `02c28a5` y no se ha repetido sobre `a57d069`; tampoco se ha probado en móvil real, compilación release ni actualización sobre una instalación real de la 1.5.0.
  - iOS queda fuera de ámbito por decisión expresa del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

R110/H110 y R111 quedan resueltos, R112 y R113 bien aplazados y no aparecen hallazgos nuevos (`APROBADA`). Queda pendiente la ronda 2 de Codex y, con ambas revisiones favorables, el permiso expreso del usuario para subir, abrir PR y fusionar.
