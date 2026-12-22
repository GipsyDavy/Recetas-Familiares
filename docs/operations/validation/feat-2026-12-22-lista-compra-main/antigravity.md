Commit: 6e16e8000b930c2a3d60dc0d689493ade859add4
Evidencia-SHA256: 7b486d807ee4f83f8977c7bcc7f5b2bb8c3ac3071672e225241c83fbfd8929ec
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: Gemini 4 Neon, esfuerzo xhigh]

Modelo y esfuerzo efectivos confirmados en la sesión: Gemini 4 Neon con esfuerzo `xhigh` (cumple el perfil recomendado en el encargo y en `docs/operations/modelos-multiagente.md` para revisión H de sincronización y migraciones).

## Estado de los hallazgos anteriores (ronda 1 sobre `a6c446f`)

1. **[Baja — ABIERTA, diferida]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingEditors.kt:144-169` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:91-92`: error de validación de `ShoppingItemDialog` emitido al `SnackbarHost` detrás del diálogo modal y `INVALID_SHOPPING_ITEM` sin mencionar el tope de `10.000.000` ni los límites de unidad/observaciones. Se mantiene diferida en `HANDOFF.md:35`.
2. **[Baja — ABIERTA, diferida]** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:63` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:131,208,658,683`: la ayuda F1 mantiene *«cualquiera puede añadir y marcar»* frente a la restricción `OWNER`/`ADMIN` del servidor (`ShoppingListService.java:262-270`), y los errores de carga/exportación siguen mostrando `ex.getMessage()` crudo. Se mantiene diferida.
3. **[Baja — ABIERTA, diferida]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:871-891` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:688-702`: «Compartir» en Android y «Exportar» en escritorio siguen omitiendo `note` (y en Android `unit` sin `quantity`; en escritorio `Double.toString()` en vez de `formatQuantity`). Se mantiene diferida.
4. **[Baja — RESUELTO]** `CONTINUAR.md:7370`: ya enlaza a `docs/operations/validation/feat-2026-12-22-lista-compra-main.json` como fuente única de pruebas vigentes en lugar de arrastrar recuentos desfasados (la línea `7371` conserva expresamente la fecha histórica de 2026-12-17/18). Queda únicamente recordar trasladar la instrucción de actualización a las notas de entrega del APK cuando se publique.
5. **[Nota informativa de ronda 1 — RESUELTA]** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:147,196-238` (`7714922`): `stockLoaded()` se lee ahora siempre en el hilo de JavaFX antes de lanzar el hilo virtual de `warmHistory(stockLoaded)`, eliminando la lectura previa de `SimpleCache` desde el hilo de fondo.

## Evaluación del diseño, coherencia, migraciones y residuos

### 1. Proporcionalidad y solidez del diseño tras las rondas 1 y 2

- **Fin de la ambigüedad de `sync_version = 0` (`8c5c40d`, `9a2af18`):** Pasar a versión inicial `1` en `@PrePersist` y `V22` para las seis entidades restantes que Android edita sin red (`recipes`, `recipe_ingredients`, `recipe_steps`, `stock_items`, `favorite_recipes`, `family_notes`, cubriendo también `StarterRecipeSeeder` y `copyRecipe`), junto con `isResentCreateOfDeleted` en sus seis `upsert*` de `SyncService.java:340,383,428,590,840,878`, ataca la causa raíz de forma limpia y proporcionada en lugar de acumular excepciones en Android. `MenuItemEntity` y `RecipePhotoEntity` quedan fuera con coherencia porque ningún cliente los sube por `sync/push`.
- **Resolución de copias heredadas al actualizar Android (`MIGRATION_3_4` + `resolveLegacyCopies` + `serverWinsWithoutBase`):**
  - El diseño es sólido, autocontenido y seguro ante fallos: `MIGRATION_3_4` marca los `0` de las 6 tablas como `UNRESOLVED_SYNC_VERSION` (`-Long.MAX_VALUE`, sin desbordar `abs`), y `pushThenPullLocked` exige resolverlos con `pullOnce(..., from = null, maxPages = 1000)` antes de armar ningún lote de push (`Repositories.kt:767-778`).
  - `serverWinsWithoutBase` (`Repositories.kt:192-194`) distingue con el máximo rigor posible sobre Room v3: si no está borrado y `createdAt == updatedAt` (copia intacta, o alta sin red ya guardada en el servidor cuya respuesta se perdió), gana el servidor; si se editó sin red (`updatedAt != createdAt`) o se borró sin subir, se conserva salvo borrado o cambio posterior en el servidor (`Instant.parse(remote.updatedAt) > Instant.parse(local.updatedAt)`); lo desconocido para el servidor pasa a alta pendiente (`0`) o se olvida si estaba borrado (`Daos.kt:327-369`). `minSdk = 26` garantiza `java.time.Instant` nativo.
  - **Aislamiento familiar y multifamilia:** Todas las consultas de `LegacyCopyDao` (`Daos.kt:315-370`) filtran por `familyId = :familyId` (o `recipeId IN (SELECT id FROM recipes WHERE familyId = :familyId)`). Un usuario con varias familias resuelve cada familia de forma independiente al activarla y sincronizarla, sin mezclar ni tocar otras familias. Si cambia de usuario o cierra sesión durante el pull completo, `pullOnce` devuelve `false` y aborta `resolveLegacyCopies` antes de `settleUnknownToServer` y antes del push.
  - **Nota menor (no bloqueante, informativa):** Si una receta creada sin red en la 1.4.1 se borra sin red en la app nueva *antes* de la primera sincronización, `forgetRecipes` elimina la cabecera antes de `settleIngredients`/`settleSteps`, dejando filas huérfanas en `recipe_ingredients`/`recipe_steps` con `UNRESOLVED_SYNC_VERSION`. No afectan a `LegacyCopyDao.exist`, ni a `observe*`, ni a `findPending` (todas filtran contra `recipes`), así que es inocuo y no justifica tocar el código ahora.
- **Unificación de apertura de Room en widgets (`AppContainer.openDatabase`):** Corregir `RecipeWidget.kt:37` y `StockWidget.kt:33` para abrir la base con `AppContainer.openDatabase(context)` (`AppContainer.kt:100-103`) evita un fallo real de `IllegalStateException` (migración `3 -> 4` ausente) si un widget se refrescaba tras instalar el APK antes que la actividad principal.
- **Subida prohibida con `403` (`Repositories.kt:913-920`):** Ejecutar el pull de recuperación con `protectPending = e.code() == 400` evita que un miembro degradado a `MEMBER` con ediciones locales pendientes en conflicto quede con el cursor detenido para siempre, conservando a la vez sus cambios locales en filas que nadie más tocó (`SyncRepositoryRoomTest.kt:138`).
- **Coherencia Android ↔ escritorio ↔ especificación:**
  - La regla del cursor de varias páginas (`firstServerTime` al completar, y `min(nextSince, firstServerTime)` al alcanzar el tope de 50 páginas) es ahora simétrica en Android (`Repositories.kt:637-662`) y escritorio (`SyncRepository.java:81-109`), respaldada por pruebas en ambos clientes (`SyncRepositoryTest.kt` y `SyncRepositoryPagingTest.java`).
  - `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md:176-191` y `CONTINUAR.md:7350-7378` describen con fidelidad exacta lo implementado en servidor, Android y escritorio.

### 2. Migraciones `V21` y `V22`, orden de despliegue y experiencia de la familia

- **`V21` vs `V22`:** La diferencia entre ambas migraciones está bien justificada y es coherente con `MIGRATION_3_4`:
  - `V21` (`shopping_lists`, `shopping_list_items`) actualiza `sync_version = 1` **y** `updated_at = CURRENT_TIMESTAMP`, porque en Android esas dos tablas pasan a `LEGACY_SYNC_VERSION` (no disparan descarga completa) y necesitan que el pull incremental entregue la versión `1`.
  - `V22` (`recipes`, `recipe_ingredients`, `recipe_steps`, `stock_items`, `favorite_recipes`, `family_notes`) actualiza `sync_version = 1` **sin tocar `updated_at`**. Esto es imprescindible: preserva el orden cronológico de recetas y notas y `lastActivityAt` de `/stats`, evita descargas inútiles en la 1.4.1 y mantiene intacto `remote.updatedAt` para el desempate de `serverWinsWithoutBase` al actualizar Android (tocar `updated_at` habría hecho que el servidor ganase artificialmente sobre ediciones hechas sin red en 1.4.1).
- **Orden obligatorio de despliegue:** Fusionar en `main` despliega automáticamente el backend en Hetzner y aplica `V21` y `V22`. El APK nuevo **nunca** debe distribuirse antes de confirmar ese despliegue (un servidor sin `V21`/`V22` y sin `@PrePersist = 1` seguiría entregando altas REST en `0`).
- **Experiencia de la familia al actualizar:**
  - Con los cambios de esta ronda, la experiencia al pasar de `1.4.1` al APK nuevo es mucho más segura: no hay crash de widgets, las copias intactas en versión `0` no sobrescriben cambios ajenos y lo editado o creado sin red en despensa, notas y recetas sobrevive y sube una sola vez.
  - Conviene tener en cuenta un matiz operativo respecto a la instrucción de `HANDOFF.md:30-31` (*«antes de instalar el APK, abrir la app actual con red y esperar a que sincronice»*): esa sincronización previa en `1.4.1` solo protege marcados hechos sin red en `shopping_list_items` (que en `1.4.1` apenas existían porque la app no permitía crear listas), mientras que abrir `1.4.1` tras desplegar todavía dispara una subida de sus copias en versión `0` de despensa/notas/recetas. Conviene distribuir el APK nuevo inmediatamente después del despliegue y, en el caso habitual sin marcados offline pendientes en listas antiguas, instalarlo cuanto antes.

### 3. Juicio sobre los residuos declarados en `CONTINUAR.md`

1. **Escrituras que tarden más de 30 s en confirmarse:** **Aceptable.** 30 s supera con holgura cualquier escritura CRUD en PostgreSQL (coincide con el `readTimeout` HTTP de Android en `AppContainer.kt:57`) y, ante un caso extremo que genere 409, `recoverFromConflict` desbloquea Android automáticamente descargando desde el principio.
2. **Versiones de Android y escritorio ya publicadas (incluida la `1.4.1`, que sigue subiendo copias en versión `0` hasta actualizarse; borrados locales en `0` de `1.4.1` que reaparecen al actualizar; 30 s + 409 en `1.4.1`; cursor de última página en binarios viejos):** **Aceptable como riesgo transitorio acotado.** El problema de copias en `0` ya existía en `1.4.1` y el backend nuevo lo mitiga de inmediato impidiendo resucitar borrados y emitiendo `1` en toda alta nueva; los borrados locales sin tombstone de `1.4.1` son irreparables desde el servidor porque el cliente antiguo los eliminó físicamente de Room sin subirlos; el resto desaparece al repartir el APK y el instalador nuevos tras el despliegue.
3. **Un 409 que descarta un cambio propio sin avisar:** **Aceptable para cerrar esta tarea.** Ahora solo se descarta la fila realmente tocada por otro miembro (no el resto del lote) y el aviso al usuario queda registrado como tarea aparte en `HANDOFF.md:36` y `CONTINUAR.md:7366`.
4. **Sin prueba automática de la interfaz de escritorio:** **Aceptable.** La lógica de paginación, tope de 50 páginas, sugerencias y repositorio en escritorio sí tiene cobertura automática, y el cambio visual/hilo FX en `ShoppingListView.java` es mínimo y verificable; sigue pendiente la prueba manual en ventana de escritorio y emulador Android antes de distribuir binarios a la familia (`CONTINUAR.md:7377`).

## Hallazgos

No hay hallazgos bloqueantes (cero Crítica, cero Alta, cero Media). Quedan las tres reservas Bajas diferidas de ronda 1 (con números de línea actualizados) y una Baja nueva en comentarios/nombres de test:

- [Severidad: Baja] `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/SyncRepositoryRoomTest.kt:41-42,68,78` — Tras `V22`, el comentario de clase sigue diciendo *«En el servidor, lo creado por REST empieza en versión 0»* y los dos primeros tests conservan el nombre *«…sobre copias con version 0»* aunque `givenOfflineEditsAndAnotherMembersChange()` (`152-160`) y `serverState()` (`178-179`) ya prueban `-1L` y `1L`. — Actualizar ese comentario y esos dos nombres en una tarea de mantenimiento posterior (sin invalidar ahora la evidencia).

- [Severidad: Baja] `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingEditors.kt:144-169` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:91-92` — (Diferida de ronda 1) Al fallar la validación al pulsar «Guardar» en `ShoppingItemDialog` (p. ej. cantidad `>= 10.000.000`, alcanzable con el tope de 12 caracteres en línea `152`), el error va al `SnackbarHost` detrás del diálogo modal y `INVALID_SHOPPING_ITEM` no indica el límite máximo ni los topes de unidad/observaciones. — Mostrar el error dentro del propio diálogo y detallar los límites.

- [Severidad: Baja] `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:63` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:131,208,658,683` — (Diferida de ronda 1) La ayuda F1 sigue diciendo *«cualquiera puede añadir y marcar»* pese a la restricción `OWNER`/`ADMIN` del backend (`ShoppingListService.java:262-270`), y los errores de carga/exportación siguen mostrando `ex.getMessage()` crudo. — Alinear `HelpContent.java:63` con el permiso vigente y traducir errores de red/API en esos puntos.

- [Severidad: Baja] `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:871-891` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:688-702` — (Diferida de ronda 1) «Compartir» en Android y «Exportar» en escritorio omiten `note` (y en Android `unit` sin `quantity`; en escritorio `Double.toString()` en vez de `formatQuantity`). — Reutilizar `shoppingDetail(...)` / `itemDetail(...)`.

## Validación ejecutada y no ejecutada

- **Ejecutada por Google Antigravity (solo lectura, sin ejecutar comandos ni modificar archivos):**
  - Lectura de las entradas preparadas en `.superpowers/revision-3/`: `encargo-antigravity.md`, `diff-correccion.patch` (1453 líneas completas), `log.txt` (131 líneas), `scan.txt`, `evidencia.json` y los primeros bloques de `diff-completo.patch`. **Nota explícita:** `.superpowers/revision-3/tests.txt` (2845 bytes) no pudo leerse con la herramienta de lectura de archivos porque fue detectado como archivo binario, por lo que no se afirman recuentos de tests tomados de ese archivo.
  - Lectura de gobernanza, estado y propio informe anterior: `HANDOFF.md`, `.agents/review-ledger.yaml`, `CONTINUAR.md`, `docs/operations/modelos-multiagente.md`, `docs/operations/piloto-gobernanza.md`, `docs/operations/LECCIONES_OPERATIVAS.md`, `docs/operations/CONTEXTO_PERMANENTE_AGENTES.md`, `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md` y `docs/operations/validation/feat-2026-12-22-lista-compra-main/antigravity.md`. No se leyó ningún informe de otro agente sobre esta tarea.
  - Revisión directa en el repositorio:
    - Backend: `SyncService.java`, `RecipeEntity.java`, `RecipeIngredientEntity.java`, `RecipeStepEntity.java`, `StockItemEntity.java`, `FavoriteRecipeEntity.java`, `FamilyNoteEntity.java`, `ShoppingListEntity.java`, `ShoppingListItemEntity.java`, `MenuItemEntity.java`, `RecipePhotoEntity.java`, `RecipeController.java`, `RecipeService.java`, `RecipeContentService.java`, `StarterRecipeSeeder.java`, `StockItemService.java`, `FavoriteRecipeService.java`, `FamilyNoteService.java`, `ShoppingListService.java`, `FamilyService.java`, `V21__shopping_sync_version_starts_at_one.sql`, `V22__sync_version_starts_at_one.sql` y `SyncControllerTest.java`.
    - Android: `AppContainer.kt`, `SessionStore.kt`, `RecetasDatabase.kt`, `Daos.kt`, `Repositories.kt`, `RecetasViewModel.kt`, `RecetasApp.kt`, `ShoppingEditors.kt`, `RecipeWidget.kt`, `StockWidget.kt`, `SyncWorker.kt`, `ExpiryNotificationWorker.kt`, `RecetasApplication.kt`, `MainActivity.kt`, `AndroidManifest.xml`, `build.gradle.kts`, `schemas/.../4.json`, `ShoppingVersionMigrationTest.kt`, `SyncRepositoryRoomTest.kt`, `SyncRepositoryTest.kt`, `SyncRepositoryE2eTest.kt` y `UpgradeSyncTest.kt` (en `diff-correccion.patch`).
    - Escritorio: `AppContext.java`, `AppSession.java`, `HelpContent.java`, `SyncRepository.java`, `ShoppingListRepository.java`, `ShoppingListView.java`, `MainWindow.java` y `SyncRepositoryPagingTest.java`.

- **Ejecutada por Claude Code (según `evidencia.json` y `scan.txt`, no ejecutada ni verificada por Google Antigravity):**
  - Evidencia sobre `6e16e8000b930c2a3d60dc0d689493ade859add4` (`ran_at: 2026-12-22T10:19:23.689Z`):
    - `backend`: `mvn -B -f backend/pom.xml test` → `exit_code: 0` (`634160 ms`).
    - `desktop`: `mvn -B -f desktop/pom.xml test` → `exit_code: 0` (`34468 ms`).
    - `android`: `gradle testDebugUnitTest --rerun-tasks` → `exit_code: 0` (`53009 ms`).
  - Seguridad (`scan.txt`, 2026-12-22 11:19:23): Semgrep 0 hallazgos (5 packs locales); TruffleHog 0 secretos verificados (3 falsos positivos conocidos `https://user:********@example.test` en tests y `LECCIONES_OPERATIVAS.md`).

- **No ejecutada por Google Antigravity:**
  - Ningún comando de terminal, compilación, suite de pruebas ni cálculo en consola del SHA-256 de `evidencia.json` (se comprobó únicamente la coincidencia textual del SHA-256 entre `encargo-antigravity.md` y `.agents/review-ledger.yaml`).
  - Lectura de `.superpowers/revision-3/tests.txt` (rechazado por la herramienta como binario).
  - Escaneo propio con Semgrep o TruffleHog.
  - Pruebas manuales en emulador Android (incluida actualización real desde 1.4.1 con widgets activos), ventana JavaFX de escritorio ni despliegue real de `V21`/`V22` en PostgreSQL/Hetzner (pendientes con orden del usuario).
  - iOS (fuera de ámbito por decisión del usuario del 2026-12-22).

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
