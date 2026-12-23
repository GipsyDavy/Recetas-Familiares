Commit: 7a5b848c82c79252bc9b0af80e9a67fa37c7621f
Evidencia-SHA256: 69094f63b1680dac610e02f48684f7033ffbf57276f8f036048a92d71e91bcfd
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión de diseño y riesgo (ronda 3 de 3) de `fix-2026-12-23-cambios-perdidos-sync` (`aea0fb2a..7a5b848c`, solo Android, Room 4 → 5). Revisión en modo solo lectura sobre los archivos preparados en `.superpowers/revision-21/`, sin modificar archivos, sin ejecutar comandos y sin lanzar subagentes.

## Estado de los hallazgos de la ronda 2

| ID | Severidad R2 | Estado en `7a5b848` | Comprobación en código y pruebas |
|---|---|---|---|
| **R60** | Bloqueante | **Resuelto** | Despensa y notas dejan de usar `PUT` REST sin versión base y suben únicamente por `SyncRepository` con `baseSyncVersion` (`Repositories.kt:677-706, 1545-1566`). Una segunda edición con respuesta perdida ya no avanza el servidor a `v5`: el servidor rechaza con `409` y la recuperación reconoce `v4` y conserva el borrado posterior (`ConcurrentEditSyncTest.kt:327-350`; también probado en emulador API 33 según `HANDOFF.md:30-31`). |
| **R61** | Alta | **Resuelto** | Se retiran `createStockItem`, `updateStockItem`, `createNote` y `updateNote` de `RecetasApi.kt`, junto a sus DTO de actualización y alta de despensa en `ApiDtos.kt`; `FamilyNoteRepository` ya no recibe `RecetasApi` (`AppContainer.kt:86`). La única descarga REST que escribe en Room (`RecipeRepository.refresh`/`loadPage` y `StockRepository.refresh`) filtra con `unlessNewerHere` en transacción (`Repositories.kt:150-153, 537-540, 667-670`), evitando que una respuesta tardía sobrescriba pendientes o versiones confirmadas más nuevas (`ConcurrentEditSyncTest.kt:440-481`). |
| **H60** | Media | **Resuelto** | Al unificar creación y edición de despensa y notas en Room → `SyncRepository` con validación previa de límites (`Repositories.kt:709-710, 1569-1570`), desaparecen tanto el desajuste entre `resultVersion = base + 1` y los `PUT` sin versión como los duplicados por alta REST con respuesta perdida. `HANDOFF.md:21-22, 36` describe la semántica unificada (conflicto sin aviso hasta sprint 2.3). |
| **R62** | Alta | **Resuelto** | `rememberSent`, `api.pushSync`, el olvido de `remembered` en rechazos `4xx` y `applyAcks` corren juntos dentro de `withContext(NonCancellable)` tras `ensureActive()` (`Repositories.kt:1144-1160`). Una cancelación previa no apunta nada; una durante el envío completa la petición y limpia lo rechazado sin borrar huellas de intentos anteriores sin respuesta (`ConcurrentEditSyncTest.kt:354-390`). |
| **H61** | Baja | **Resuelto** | `forget(remembered)` se ejecuta ahora dentro de `withContext(NonCancellable)` al capturar `HttpException` y comprueba `acceptsAcks(session)` dentro de `transactor.run` (`Repositories.kt:1155`). |
| **R63** | Alta | **Resuelto** | `unmarkedAfterwards` (`Repositories.kt:881-891`) resuelve únicamente por `resultVersion` cuando existe alguna predicción en `sent_changes` para ese favorito local (`expected.isNotEmpty()`), y solo compara `updatedAt` cuando no hay versión esperada. Cubierto con reloj adelantado en `ConcurrentEditSyncTest.kt:744-752` y sin versión conocida en `:767-780`. |
| **R64** | Alta | **Resuelto** | `contentDigest()` de `FamilyNoteEntity` incluye `recipeId` (`Repositories.kt:165`); `FamilyNoteRepository.update` conserva `current.recipeId` (`:1561`) y se elimina `UpdateNoteRequestDto`; `readPendingBatch` ejecuta `detachFromDeletedRecipes(familyId)` (`Daos.kt:325-329`, `Repositories.kt:1019`) para que una nota pendiente ligada a una receta borrada suba sin ella y no provoque un `400` de lote completo (`ConcurrentEditSyncTest.kt:394-437`). |
| **R65** | Media | **Resuelto** | `RecipeSaveTest.kt:82-91, 189-201` usa una base SQLite en disco (`cierre.db`), la cierra y la vuelve a abrir con nuevos repositorios tras la respuesta perdida, y la borra en `tearDown`. |
| **R66** | Baja | **Bien aplazado** | Sin medición que justifique añadir índices ni alterar el esquema para el volumen propio de una app familiar; queda anotado en `HANDOFF.md:37` junto a R55. |

---

## Hallazgos nuevos

Ninguno impide aprobar ni integrar esta tarea.

### H70 — Baja (desfase documental tras los cambios de la ronda 3 · fuera de `owned_paths` · no impide aprobar)
- **Ubicación:** `docs/roadmap.md:17, 19, 22`.
- **Origen:** Introducido por la ampliación de la ronda 3 al pasar creación y edición de despensa y notas a Room + `SyncRepository` y mantener abiertos sus formularios hasta guardar (`docs/roadmap.md` no forma parte de `owned_paths` de esta tarea).
- **Escenario concreto:** Quien abra el sprint 3.2 leerá en `docs/roadmap.md:22` «no cerrar los formularios antes de guardar (el de recetas ya lo hace desde el 2.1)» y en `:19` «que solo sube recetas así», cuando `StockScreens.kt:111-125`, `NotesScreens.kt:96-110` y `RecetasViewModel.kt:1013-1071` ya mantienen abiertos los formularios de despensa y notas hasta confirmar el guardado y los suben por sincronización. La fila del sprint 2.2 (`:17`) tampoco recoge todavía la retirada de la vía REST de despensa y notas.
- **Propuesta mínima:** Actualizar esas tres líneas de `docs/roadmap.md` al cerrar el sprint 2.2 o al abrir el 2.3/3.2.

### H71 — Baja (textos validados con `trim()` guardados sin recortar en repositorio y DTO huérfano · introducido en ronda 3 · no impide aprobar)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:677-706, 1545-1566`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/remote/dto/ApiDtos.kt:306-311`.
- **Origen:** Introducido por este cambio (ronda 3).
- **Escenario concreto:**
  1. `StockRepository.isValid` y `FamilyNoteRepository.isValid` comprueban los límites recortando espacios (`validShoppingName`, `validItemFields`, `body.trim()`), pero `create` y `update` guardan los argumentos sin recortar en Room (a diferencia de `ShoppingListRepository`, que guarda `cleanName` y `trim()?.ifBlank { null }`). Hoy `StockForm` (`StockScreens.kt:421-422`) y `NoteForm` (`NotesScreens.kt:322`) ya recortan antes de llamar, así que no falla desde la interfaz actual, pero un futuro llamador directo que pase 180 caracteres con espacios en los extremos superaría `@Size(max = 180)` antes del `trimRequired` del servidor y provocaría `400` en el lote.
  2. Al retirar las cuatro llamadas REST de despensa y notas, `CreateNoteRequestDto` (`ApiDtos.kt:306-311`) quedó sin uso en los archivos revisados (`RecetasApi.kt` y `Repositories.kt`), a diferencia de los otros tres DTO ya eliminados.
- **Propuesta mínima:** Guardar las cadenas recortadas (y vacías como `null` en `unit`/`note`) en `StockRepository` y `FamilyNoteRepository`, y retirar `CreateNoteRequestDto` en la siguiente tarea de Android.

### H72 — Baja (dos casos límite acotados de concurrencia en formularios y desvinculación de notas · introducido en ronda 3 · no impide aprobar)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:700-704, 1019, 1560-1563`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:325-329`.
- **Origen:** Parcialmente introducido por este cambio (en el punto 1, el `PUT` REST anterior ya sobrescribía siempre, y el patrón coincide con `ShoppingListRepository.updateItem`; el punto 2 es nuevo de ronda 3).
- **Escenario concreto:**
  1. Si una persona abre `StockForm` o `NoteForm` para editar una fila (`v3`), durante la edición corre una sincronización en segundo plano que descarga un cambio de otra persona (`v4`), y después pulsa «Guardar», `update` relee `current` (`v4`) y escribe todos los campos del formulario con `syncVersion = -4`, sobrescribiendo en la siguiente subida también campos que no tocó (mientras que sin esa descarga intermedia gana la versión del servidor por `409`). Es una ventana mucho menor que el `PUT` REST anterior.
  2. Si sin red una persona edita una nota asociada a una receta `r-1` y además borra `r-1`, y otra persona había editado `r-1` en el servidor (por lo que el borrado de `r-1` choca con `409` y `r-1` sobrevive), `readPendingBatch` habrá ejecutado `detachFromDeletedRecipes` antes del primer envío y el reintento subirá la nota sin su vínculo a `r-1` (igual si un `MEMBER` intenta borrar `r-1` y recibe `403`).
- **Propuesta mínima:** No requiere cambios en esta tarea; valorar en el sprint 2.3 (al diseñar el manejo de conflictos) si merece la pena aplicar fusión campo a campo como en `RecipeRepository.update` o advertir si la fila cambió con el formulario abierto.

---

## Valoración de diseño, riesgos y documentación

- **Qué ve y qué conserva cada persona (con red, sin red, respuesta perdida y cambios simultáneos):**
  - *Flujo único offline-first:* Marcar/quitar favoritos, borrar recetas y crear/editar/borrar despensa y notas se guardan primero en Room y lanzan `syncSoon` de inmediato, con `SyncWorker` como respaldo al volver la red. Desaparecen los duplicados en altas con respuesta perdida, el doble toque en «Guardar» queda bloqueado (`RecetasViewModel.kt:1027-1054`), y `unlessNewerHere` impide que un refresco de lista devuelva una versión anterior o reviva algo recién borrado.
  - *Validación y errores en formulario:* Lo que el servidor rechazaría no entra en Room ni envenena el lote; el formulario permanece abierto conservando lo escrito y el mensaje se muestra por `_userMessage` (retirando el estado `error` local que antes no se veía dentro del formulario). Queda como comportamiento preexistente de `StockForm` (`StockScreens.kt:421-422`) que una cantidad no numérica o con coma (`1,5`) se convierte silenciosamente en `null` mediante `toDoubleOrNull()` (no introducido aquí; relacionado con H33).
  - *Respuesta perdida y conflictos:* El reconocimiento por `(id, resultVersion, content)` en `sent_changes` (con `recipeId` incluido en notas) conserva ediciones y borrados posteriores tras una respuesta perdida, y `NonCancellable` evita dejar huellas de envíos no realizados o rechazados con `4xx`. Cuando dos personas cambian la misma fila sin sincronizar entre medias, gana quien llegó primero al servidor (ahora de forma homogénea en recetas, compra, despensa y notas, sin aviso hasta el sprint 2.3).
  - *Favoritos y contenido de recetas borradas:* `unmarkedAfterwards` ya no depende de relojes cuando Room conoce la versión del favorito retirado; las sugerencias de la compra y el filtro por despensa excluyen de inmediato ingredientes de recetas borradas (`Daos.kt:60-61`), y `settleContentOfDeletedRecipe` limpia el contenido al confirmarse el borrado.
  - *Permisos (`MEMBER`):* `FORBIDDEN_FAVORITE`, `FORBIDDEN_STOCK`, `FORBIDDEN_NOTE` y `FORBIDDEN_DELETE` explican con claridad que lo guardado queda solo en el móvil o que lo quitado sigue estando para el resto de la familia, sin bloquear la descarga de cambios ajenos. En servidor, `SyncService.push` (`SyncService.java:320, 353, 360`) ya dispara los avisos de novedades del sprint 2.4 para recetas, despensa y notas.
- **Actualización desde la 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - `MIGRATION_4_5` (`AppContainer.kt:129-133`) coincide exactamente en nombre, columnas, tipos, nulabilidad y clave primaria `(id, resultVersion, content)` con `Entities.kt:155-156` y `5.json:761-805`, está registrada en `AppContainer.openDatabase` (compartido por app y widgets) y es estrictamente aditiva: conserva todo lo pendiente de la 1.5.0 (y encadena `3 → 4 → 5` desde la 1.4.1). Cubierto en `UpgradeSyncTest.kt:200-212`.
  - Si un usuario traía una nota o artículo no válido guardado sin red en la 1.5.0, ahora al editarlo se le explica cómo corregirlo y al borrarlo se envía sin payload (`Repositories.kt:1078, 1084`), desbloqueando el lote.
  - Vuelta atrás: antes de publicar versión con Room 5 es directa en Git; una vez publicada, exige una versión hacia delante manteniendo Room ≥ 5, tal como declara `HANDOFF.md:38`.
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - `sent_changes` solo almacena `(id, resultVersion, sha256, familyId)`, sin texto claro adicional, y tanto `findAll` como `forgetSettled` filtran por `familyId` (sin fuga al cambiar de familia activa).
  - Al formar parte de `RecetasDatabase` (`RecetasDatabase.kt:18`), `database.clearAllTables()` la vacía al cerrar sesión, borrar la cuenta, cambiar de servidor con sesión abierta o iniciar sesión con otro usuario/servidor (protegido por `pendingWipe` e `invalidateCache()`). Tanto `rememberSent` (`isCurrent`) como `forget(remembered)` (`acceptsAcks`) comprueban la sesión/generación dentro de transacción, impidiendo repoblar `sent_changes` tras el vaciado. Sigue pendiente (no bloqueante) una aserción explícita sobre `sent_changes` en `SessionChangeSyncTest` y el tratamiento general de pendientes al salir/cambiar de sesión en el sprint 6.2 (R18, R23, R25, R26).
- **Proporcionalidad:**
  - La solución es proporcionada y más sencilla que en rondas anteriores: retira `deleteRow` y diez llamadas REST duplicadas en Android, unifica el modelo de escritura offline-first sin tocar backend ni contratos, y acota la complejidad en una única tabla auxiliar con limpieza automática.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` coincide con el código, las pruebas (`355` pruebas exactas en `tests.txt`), lo probado en emulador (declarando con honestidad que la actualización Room 4 → 5 y el favorito remarcado son de la ronda 1 y no se repitieron) y los residuos reales.
  - `docs/roadmap.md` presenta el desfase menor recogido en **H70**.

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Nada (cero hallazgos Bloqueantes, Altos o Medios; todos los hallazgos bloqueantes y altos de la ronda 2 están resueltos y verificados).
- **Puede ir a una tarea posterior:**
  - **H70** (Baja): actualizar las líneas de los sprints 2.2, 2.4 y 3.2 en `docs/roadmap.md`.
  - **H71** (Baja): recortar textos al persistir en `StockRepository`/`FamilyNoteRepository` y retirar `CreateNoteRequestDto` sin uso.
  - **H72** (Baja): valorar el comportamiento cuando una sincronización en segundo plano actualiza una fila con el formulario abierto (sprint 2.3).
  - Residuos ya declarados: aserción de vaciado de `sent_changes` en `SessionChangeSyncTest`, coste con mucho pendiente (**R55**/**R66**), avisos de conflicto y R31/R33 (sprint 2.3), cierre/cambio de sesión con pendientes y R18/R23/R25/R26 (sprint 6.2) e iOS (fuera de ámbito por decisión del usuario).

---

## Validación

- **Ejecutada (inspección en solo lectura sobre `.superpowers/revision-21/`, sin ejecutar comandos):**
  - Revisión completa de `diff-ronda3.patch`, `diff-tarea.patch` (esquema `5.json`, migración, DAO, entidades, API, DTO y repositorios), `log.txt`, informes de ronda 2 (`ronda2-codex.md`, `ronda2-antigravity.md`), `evidencia.json` (`commit: 7a5b848c82c79252bc9b0af80e9a67fa37c7621f`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, 115.079 ms, 21 rutas en `owned_paths`), `tests.txt` (recuento independiente confirmado: 355 pruebas en 34 clases, 0 omitidas/fallos/errores), `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes) y las fuentes aportadas (`Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `StockScreens.kt`, `NotesScreens.kt`, `SyncService.java`, `HANDOFF.md`, `roadmap.md` y las suites de pruebas).
- **No ejecutada:**
  - Google Antigravity no ha ejecutado Gradle, compilaciones, pruebas de mutación, herramientas de escaneo ni `owasp-compliance-checker` (sesión en solo lectura).
  - Según lo declarado en `HANDOFF.md` y el encargo: no se ha repetido en emulador la actualización Room 4 → 5 tras el cambio de esquema de la ronda 2 (que añadió `resultVersion` a `MIGRATION_4_5`), ni la prueba del favorito remarcado por otra persona; tampoco se ha probado en móvil real, compilación release ni actualización sobre un APK 1.5.0 instalado.
  - iOS excluido por decisión expresa del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

Todos los hallazgos bloqueantes, altos y medios de la ronda 2 están resueltos y respaldados por pruebas; solo quedan tres observaciones menores (H70, H71 y H72, todas Baja) que no impiden aprobar ni integrar esta tarea.
