# Lista de la compra manual — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Crear y editar listas de la compra a mano en Android (también sin cobertura) y en escritorio, con
sugerencias sacadas de listas anteriores, despensa y recetas.

**Architecture:** Sin cambios en el servidor: se usan los endpoints CRUD existentes y `sync/push`, que ya acepta
listas y productos. En Android, repositorio con el patrón offline de `StockRepository` y push ampliado; las
sugerencias son una función pura sobre los datos de Room. En escritorio, la misma regla en Java sobre una caché en
memoria que se llena con la sincronización.

**Tech Stack:** Kotlin + Compose + Room + Retrofit + MockK (Android); Java 21 + JavaFX + JUnit (escritorio).

**Spec:** `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md`

## Global Constraints

- Límites del servidor, validados en el cliente antes de guardar o encolar: lista `name` 1–180 tras `trim`;
  producto `name` 1–180, `unit` ≤ 40, `note` ≤ 255, `quantity` ≥ 0 o vacío, `position` ≥ 1.
- Sugerencias: prioridad listas anteriores > despensa > recetas; máx. 8 al escribir; «Habituales» máx. 20.
- Normalización: minúsculas, `trim`, espacios internos colapsados, sin tildes (`Normalizer` NFD sin marcas).
- Convención offline: `syncVersion > 0` sincronizado, `= 0` creado sin red, `< 0` editado o borrado sin red
  (`dirtyVersion`). Borrar algo con `syncVersion == 0` lo elimina en local sin red.
- Solo datos de la familia activa (`sessionStore.familyId`). Las notas no van a logs.
- Textos fijos: «Añadir producto», «Habituales», «Nueva lista», nombre propuesto `Compra del 17 de diciembre`
  (`"Compra del " + d 'de' MMMM`, `Locale("es")`), «Deshacer». Escritorio sin red: «No hay conexión; el producto no
  se ha guardado. Prueba de nuevo.»
- Android se ejecuta desde `android/` con `gradle`; Robolectric necesita
  `JAVA_TOOL_OPTIONS=-Drobolectric.dependency.dir=<carpeta>` (ver memoria del entorno). Sin dependencias nuevas.
- Dos PR: Android (tareas 1–5) y escritorio (tareas 6–9). Commits con `Task: M`, `Agent: Claude Code` y
  `Co-Authored-By`.

## Review Focus

1. Un producto o lista inválido encolado sin red envenenaría todo el push (400 en cada intento). Se valida antes de
   encolar: prueba en la tarea 2.
2. Borrar sin red una lista creada sin red, con productos también creados sin red: no debe subir productos
   huérfanos. Prueba en la tarea 2.
3. Un pull no debe pisar una lista pendiente de subir (hoy solo se protegen los productos). Prueba en la tarea 3.
4. «Plátanos», «platanos » y «PLÁTANOS» son una sola sugerencia. Prueba en la tarea 1.
5. Cantidad escrita con coma («1,5») se guarda como 1.5; texto no numérico deja la cantidad vacía sin bloquear.
   Prueba en la tarea 4.

---

## PR 1 · Android

### Task 1: Regla de sugerencias

**Files:**
- Create: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/shopping/ShoppingSuggestions.kt`
- Test: `android/app/src/test/java/org/gipsybuho/recetasfamiliares/shopping/ShoppingSuggestionsTest.kt`

**Interfaces:**
- Produces:
  - `enum class SuggestionSource { HISTORY, STOCK, RECIPE }`
  - `data class ShoppingSuggestion(val name: String, val quantity: Double?, val unit: String?, val note: String?, val source: SuggestionSource, val timesUsed: Int, val lastUsedAt: String?)`
  - `object ShoppingSuggestions`:
    - `fun normalize(name: String): String`
    - `fun catalog(history: List<ShoppingListItemEntity>, stock: List<StockItemEntity>, ingredients: List<RecipeIngredientEntity>, excludeListId: String?): List<ShoppingSuggestion>` — ordenado; `history` ya viene sin borrados ni listas borradas (tarea 2).
    - `fun matching(catalog: List<ShoppingSuggestion>, query: String, alreadyInList: Set<String>, limit: Int = 8): List<ShoppingSuggestion>`
    - `fun habituales(catalog: List<ShoppingSuggestion>, alreadyInList: Set<String>, limit: Int = 20): List<ShoppingSuggestion>` — solo `HISTORY`.

- [ ] **Step 1: Write the failing tests** (nombres y asertos)
  - `normaliza mayusculas tildes y espacios`: `normalize("  PLÁTANOS  de  Canarias ") == "platanos de canarias"`.
  - `historial manda y rellena la ultima cantidad unidad y nota`: dos ítems «Leche» (1 `ud`, `"entera"`, 2026-12-01) y «leche» (6 `bricks`, `"desnatada"`, 2026-12-10) → una sola sugerencia con la forma escrita más reciente, `name="leche"`, `quantity=6.0`, `unit="bricks"`, `note="desnatada"`, `timesUsed=2`, `source=HISTORY`.
  - `misma clave en despensa y receta no duplica y conserva HISTORY`.
  - `orden por veces usado luego reciente luego alfabetico`.
  - `despensa antes que receta cuando ninguno tiene historial`: stock «Arroz», ingrediente «Ajo» → `[Arroz, Ajo]`.
  - `excluye los productos de la lista abierta del historial`: ítems con `shoppingListId == excludeListId` no cuentan.
  - `matching por prefijo de palabra`: query `"cana"` encuentra «plátanos de Canarias»; `"ana"` no.
  - `matching excluye lo que ya esta en la lista y limita a 8`.
  - `matching con query vacia devuelve lista vacia`.
  - `habituales solo historial y maximo 20`.
- [ ] **Step 2: Run** `gradle testDebugUnitTest --tests '*ShoppingSuggestionsTest'` → FAIL (no compila).
- [ ] **Step 3: Implement** `ShoppingSuggestions` (agrupar por `normalize`; HISTORY toma datos del ítem con `updatedAt` mayor; STOCK y RECIPE solo nombre, `timesUsed = 0`).
- [ ] **Step 4: Run** el mismo comando → PASS.
- [ ] **Step 5: Commit** `feat(android): regla de sugerencias de la lista de la compra`.

### Task 2: Repositorio con altas, ediciones y bajas, también sin red

**Files:**
- Modify: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/remote/dto/ApiDtos.kt` (junto a `UpdateShoppingListItemRequestDto`)
- Modify: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/remote/RecetasApi.kt:214-220`
- Modify: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt` (`ShoppingListDao`, `ShoppingListItemDao`)
- Modify: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:680-711`
- Test: `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/ShoppingListRepositoryOfflineTest.kt` (mismo estilo que `StockRepositoryOfflineTest`)

**Interfaces:**
- Consumes: `dirtyVersion`, `ShoppingListDto.toEntity()`, `ShoppingListItemDto.toEntity()` (ya en `Repositories.kt`).
- Produces:
  - DTOs: `CreateShoppingListRequestDto(name: String, plannedFrom: String? = null, plannedTo: String? = null, note: String? = null, completed: Boolean = false)`, `UpdateShoppingListRequestDto` (mismos campos), `CreateShoppingListItemRequestDto(position: Int, name: String, quantity: Double?, unit: String?, checked: Boolean = false, note: String?)`.
  - Retrofit: `createShoppingList(familyId, body): ShoppingListDto` (POST `.../shopping-lists`), `updateShoppingList(familyId, listId, body): ShoppingListDto` (PUT), `deleteShoppingList(familyId, listId)` (DELETE), `createShoppingListItem(familyId, listId, body): ShoppingListItemDto` (POST `.../items`), `deleteShoppingListItem(familyId, listId, itemId)` (DELETE).
  - DAO lista: `findPendingUpsert(familyId): List<ShoppingListEntity>` (`syncVersion <= 0 AND deleted = 0`), `findPendingDelete(familyId)` (`syncVersion < 0 AND deleted = 1`), `findPendingIds(familyId): List<String>`, `findByIdForFamily(id, familyId): ShoppingListEntity?`, `deleteById(id)`.
  - DAO producto: `findPendingUpsert` (sustituye a `findPendingCheck`, misma consulta), `findPendingDelete(familyId)` (`syncVersion < 0 AND deleted = 1`), `findByList(listId): List<ShoppingListItemEntity>` (incluye borrados), `deleteByListId(listId)`, `deleteById(id)`, `observeHistory(familyId): Flow<List<ShoppingListItemEntity>>` (ítems y listas no borrados), `maxPosition(listId): Int?`.
  - `ShoppingListRepository`:
    - `suspend fun createList(name: String): String?` (devuelve el id; `null` si inválido o sin familia)
    - `suspend fun renameList(list: ShoppingListEntity, name: String): Boolean`
    - `suspend fun deleteList(list: ShoppingListEntity)`
    - `suspend fun addItem(listId: String, name: String, quantity: Double?, unit: String?, note: String?): Boolean`
    - `suspend fun updateItem(item: ShoppingListItemEntity, name: String, quantity: Double?, unit: String?, note: String?): Boolean`
    - `suspend fun deleteItem(item: ShoppingListItemEntity)`
    - `val history: Flow<List<ShoppingListItemEntity>>` (vía `familyScopedListFlow`)
    - `checkItem` sin cambios.
  - Validación en `Repositories.kt`: `internal fun validShoppingName(name: String): String?` (devuelve el nombre recortado o `null`) e `internal fun validItemFields(unit: String?, note: String?, quantity: Double?): Boolean`.

- [ ] **Step 1: Write the failing tests**
  - `createList offline guarda con syncVersion 0 y nombre recortado`.
  - `createList con nombre en blanco o de 181 caracteres no guarda ni llama a la api`.
  - `addItem online usa posicion maxima mas uno`: `maxPosition = 3` → request con `position = 4`.
  - `addItem offline guarda con syncVersion 0`.
  - `addItem con nota de 256 o unidad de 41 caracteres no guarda nada` (Review Focus 1).
  - `updateItem offline marca dirty conservando la version base`: `syncVersion 5` → `-5`.
  - `deleteItem con syncVersion 0 borra en local sin red`.
  - `deleteItem sincronizado offline marca deleted y dirty`.
  - `deleteList creada offline borra la lista y sus productos en local sin red` (Review Focus 2): `deleteByListId` y `deleteById` llamados, ninguna llamada a la api.
  - `deleteList sincronizada offline marca deleted la lista y sus productos dirty`.
  - `operaciones sobre una lista de otra familia no hacen nada`.
- [ ] **Step 2: Run** `gradle testDebugUnitTest --tests '*ShoppingListRepositoryOfflineTest'` → FAIL.
- [ ] **Step 3: Implement** DTOs, endpoints, consultas y métodos con el patrón de `StockRepository.create/update/delete` (API primero; si lanza algo que no es `CancellationException`, copia local). Sin cambio de versión de la base de datos: solo consultas nuevas.
- [ ] **Step 4: Run** el mismo comando → PASS; después `gradle testDebugUnitTest` completo → PASS.
- [ ] **Step 5: Commit** `feat(android): crear, editar y borrar listas y productos, también sin red`.

### Task 3: Subir listas y productos pendientes

**Files:**
- Modify: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:527-546` (pull) y `:557-637` (push)
- Test: `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/SyncRepositoryTest.kt`

**Interfaces:**
- Consumes: consultas de la tarea 2; `SyncShoppingListPushItemDto`, `SyncShoppingListItemPushItemDto`, `pushBaseVersion`.
- Produces: `SyncPushRequestDto.shoppingLists` relleno; nada nuevo para otras tareas.

- [ ] **Step 1: Write the failing tests**
  - `push incluye listas pendientes nuevas y borradas`: una lista `syncVersion 0` y otra `-3, deleted` → `shoppingLists` con `baseSyncVersion null` y `3, deleted = true`.
  - `push incluye productos pendientes nuevos editados y borrados`: borrados con `deleted = true`, `shoppingListId` y `position` del ítem.
  - `push sin pendientes de compra manda shoppingLists y shoppingListItems null`.
  - `pull protegido no pisa una lista pendiente` (Review Focus 3): lista local `syncVersion 0` y la misma id en la respuesta del pull → no se sobrescribe.
- [ ] **Step 2: Run** `gradle testDebugUnitTest --tests '*SyncRepositoryTest'` → FAIL.
- [ ] **Step 3: Implement**: en el push, `shoppingLists` = `findPendingUpsert` + `findPendingDelete` (borrado como `SyncShoppingListPushItemDto(id, base, deleted = true)`); `shoppingListItems` = upsert + delete. El servidor procesa listas antes que productos (`SyncService.java:286-292`), así que basta con el mismo lote. En el pull, filtrar `response.shoppingLists` con `withoutPendingIds(pendingShoppingListIds)` igual que los productos.
- [ ] **Step 4: Run** el mismo comando y luego la suite completa → PASS.
- [ ] **Step 5: Commit** `feat(android): la sincronización sube listas y productos pendientes`.

### Task 4: ViewModel y pantallas

**Files:**
- Modify: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:701-717`
- Modify: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:681-800` (`ShoppingListScreen`, `ShoppingListDetail`, `ShoppingItemRow`)
- Create: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingEditors.kt` (campo con sugerencias, diálogo de producto, hoja «Habituales»)
- Test: `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModelTest.kt`

**Interfaces:**
- Consumes: tareas 1 y 2.
- Produces (ViewModel): `fun suggestionsFor(listId: String, query: Flow<String>): Flow<List<ShoppingSuggestion>>`, `fun habitualesFor(listId: String): Flow<List<ShoppingSuggestion>>`, `fun createShoppingList(onCreated: (String) -> Unit)`, `fun renameShoppingList(list, name)`, `fun deleteShoppingList(list)`, `fun addShoppingItem(listId, name, quantityText: String, unit, note)`, `fun addShoppingItems(listId, picks: List<ShoppingSuggestion>)`, `fun updateShoppingItem(item, name, quantityText, unit, note)`, `fun deleteShoppingItem(item)`, `fun restoreShoppingItem(item)` (para «Deshacer»: vuelve a añadir con los mismos datos).
  - `internal fun parseQuantity(text: String): Double?` — admite coma o punto; vacío o no numérico → `null`; negativo → `null`.

- [ ] **Step 1: Write the failing tests**
  - `parseQuantity acepta coma y punto`: `"1,5" → 1.5`, `"2" → 2.0`, `"" → null`, `"mucho" → null`, `"-1" → null` (Review Focus 5).
  - `suggestionsFor combina historial despensa y recetas de la familia activa`.
  - `createShoppingList propone Compra del 17 de diciembre` (reloj fijo inyectado o fecha pasada por parámetro).
- [ ] **Step 2: Run** `gradle testDebugUnitTest --tests '*RecetasViewModelTest'` → FAIL.
- [ ] **Step 3: Implement** ViewModel y UI:
  - Lista de listas: botón «Nueva lista» (crea y abre el detalle); menú por lista con «Renombrar» (diálogo) y «Borrar» (confirmación y háptico).
  - Detalle: `OutlinedTextField` fijo arriba «Añadir producto»; debajo, mientras hay texto, hasta 8 sugerencias; tocar una añade con sus datos; Intro o botón añade solo el nombre y limpia el campo. Botón «Habituales» abre una hoja con casillas y «Añadir».
  - Tocar un producto abre el diálogo de edición (nombre, cantidad, unidad, nota). Quitar desde el menú del producto, con `Snackbar` «Deshacer».
  - Animaciones según `CLAUDE.md` §17 (`AnimatedVisibility` en sugerencias, `animateItem` en la lista). `contentDescription` en botones de icono.
- [ ] **Step 4: Run** la suite completa y `gradle :app:assembleDebug` → PASS / BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `feat(android): pantallas para escribir la lista de la compra`.

### Task 5: Ayuda, comprobación en el emulador y cierre de la PR 1

**Files:**
- Modify: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.kt:50,56` y `ui/RecetasApp.kt:704` (textos de ayuda de la lista)
- Modify: `android/app/src/test/java/org/gipsybuho/recetasfamiliares/core/HelpContentTest.kt`
- Modify: `CONTINUAR.md`

- [ ] **Step 1: Test** `la ayuda de la lista no promete generarla desde el menu`: ningún texto de ayuda de la lista contiene «menú» junto a «generar». Ejecutar → FAIL.
- [ ] **Step 2:** Reescribir esos textos para contar lo que existe: escribir productos, sugerencias, «Habituales», funciona sin cobertura. Ejecutar → PASS.
- [ ] **Step 3:** Emulador con cuenta de prueba (memoria «Pilotar Android»): crear lista, añadir con y sin sugerencia, modo avión, añadir y borrar, volver a red, comprobar en el servidor que llegó. Borrar la cuenta de prueba.
- [ ] **Step 4:** `pwsh -NoProfile -File scripts/security/run-security-scan.ps1 -Mode sprint -NoVerify` → salida 0. `/VibeSec` por tocar sincronización offline (`CLAUDE.md`).
- [ ] **Step 5:** Entrada en `CONTINUAR.md`; commit, push y PR «Lista de la compra manual en Android».

---

## PR 2 · Escritorio

### Task 6: Regla de sugerencias en Java

**Files:**
- Create: `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/state/ShoppingSuggestions.java`
- Test: `desktop/src/test/java/org/gipsybuho/recetasfamiliares/ui/state/ShoppingSuggestionsTest.java`

**Interfaces:**
- Produces: `record ShoppingSuggestion(String name, Double quantity, String unit, String note, Source source, int timesUsed, String lastUsedAt)`, `enum Source { HISTORY, STOCK, RECIPE }`, y estáticos `normalize(String)`, `catalog(List<ShoppingListItemDto> history, List<StockItemDto> stock, List<RecipeIngredientDto> ingredients, String excludeListId)`, `matching(catalog, String query, Set<String> alreadyInList, int limit)`, `habituales(catalog, Set<String> alreadyInList, int limit)`.

- [ ] **Step 1:** Mismas pruebas que la tarea 1, en JUnit. Run `mvn -B -f desktop/pom.xml test -Dtest=ShoppingSuggestionsTest` → FAIL.
- [ ] **Step 2:** Implementar con la misma regla. Run → PASS.
- [ ] **Step 3:** Commit `feat(desktop): regla de sugerencias de la lista de la compra`.

### Task 7: Repositorio con caché y escrituras

**Files:**
- Modify: `desktop/src/main/java/org/gipsybuho/recetasfamiliares/api/dto/SyncDtos.java` (`ShoppingDtos`)
- Modify: `desktop/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/ShoppingListRepository.java`
- Test: `desktop/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/ShoppingListRepositoryHttpTest.java` (estilo `FamilyRepositoryHttpTest`) y un caso más en `UpdateFromSyncTest.java`

**Interfaces:**
- Produces: records `CreateShoppingListRequest(String name, String plannedFrom, String plannedTo, String note, boolean completed)`, `UpdateShoppingListRequest` (igual), `CreateShoppingListItemRequest(int position, String name, Double quantity, String unit, boolean checked, String note)`; métodos `createList(String name)`, `renameList(ShoppingListDto, String)`, `deleteList(String listId)`, `addItem(String listId, int position, String name, Double quantity, String unit, String note)`, `updateItem(ShoppingListItemDto, String name, Double quantity, String unit, String note)`, `deleteItem(ShoppingListItemDto)`, `List<ShoppingListItemDto> historyItems()`; `updateFromSync` guarda en memoria listas e ítems no borrados por id, y `clearCache()` al cerrar sesión.

- [ ] **Step 1: Tests**: rutas y cuerpos de cada llamada contra el servidor simulado; `updateFromSync` deja en `historyItems()` solo ítems no borrados de listas no borradas; nombre inválido no llama a la red.
- [ ] **Step 2:** Run → FAIL. **Step 3:** Implementar. **Step 4:** `mvn -B -f desktop/pom.xml test` → PASS.
- [ ] **Step 5:** Commit `feat(desktop): crear, editar y borrar listas y productos`.

### Task 8: Pantalla de escritorio

**Files:**
- Modify: `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java`

- [ ] **Step 1:** «Nueva lista», renombrar y borrar (confirmación); en el detalle, campo «Añadir producto» con lista emergente de sugerencias (máx. 8), «Habituales», edición en línea y quitar. Toda llamada de red en `Task`; el aviso de sin red usa el texto fijo y no vacía el campo. Tooltips en botones sin texto; animaciones de `CLAUDE.md` §17.
- [ ] **Step 2:** `mvn -B -f desktop/pom.xml -DskipTests compile` y suite → OK. Comprobar en la ventana con cuenta de prueba (memoria «Pilotar la GUI de Desktop»); borrar la cuenta.
- [ ] **Step 3:** Commit `feat(desktop): pantalla para escribir la lista de la compra`.

### Task 9: Ayuda y cierre de la PR 2

**Files:**
- Modify: `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:55,60,136,141`, `ui/ShoppingListView.java:58`, `desktop/src/test/.../core/HelpContentTest.java`, `CONTINUAR.md`

- [ ] **Step 1:** Prueba de ayuda igual que la tarea 5 (FAIL → reescribir → PASS).
- [ ] **Step 2:** Escaneo en modo sprint → salida 0; `CONTINUAR.md`; commit, push y PR «Lista de la compra manual en escritorio».
