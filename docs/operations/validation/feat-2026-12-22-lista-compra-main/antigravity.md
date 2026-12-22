Commit: a6c446ff35644cbc6e0e9ae1675bb375d5c2e80e
Evidencia-SHA256: fd378d28c88c5049255d1401d54deaa498e2dfba0882f0a59832039b64f8e7ed
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: Gemini 4 Neon, esfuerzo xhigh]

Modelo y esfuerzo efectivos confirmados en la sesión: Gemini 4 Neon con esfuerzo `xhigh` (cumple el perfil recomendado en el encargo y en `docs/operations/modelos-multiagente.md` para revisión H de sincronización y migraciones).

## Estado de los hallazgos anteriores (`feat-2026-12-18-lista-compra-cierre`)

1. **[Media — RESUELTO]** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:147,215-233` («Nueva lista» no cargaba historial ni despensa tras arrancar con sesión persistida).
   - `createList()` lanza `Thread.ofVirtual().start(this::warmHistory)` al abrir `showItemsDialog`, y `warmHistory()` carga `loadHistory(HISTORY_LISTS)` y, si la caché de despensa está vacía, consulta `StockRepository.load()` y la vuelca en el hilo JavaFX comprobando `stale(started) || !cache.getItems().isEmpty()`.
   - El aislamiento entre familias queda cubierto por el contador `generation` (`stale(started)`); si se cambia de familia o se cierra sesión durante la carga, la respuesta se descarta sin contaminar la familia nueva.
   - Nota informativa (no bloqueante): los ingredientes de recetas (`RecipeRepository.getIngredientCache()`) siguen dependiendo de `sync/pull` porque el backend no ofrece un listado agregado de ingredientes por familia; no hacer N+1 peticiones en escritorio es proporcionado. Asimismo, la comprobación previa `isEmpty()` en `ShoppingListView.java:222` lee `SimpleCache` desde el hilo virtual, pero la comprobación definitiva y la escritura ocurren en `Platform.runLater` (`ShoppingListView.java:225-229`), por lo que no corrompe estado.

2. **[Baja — ABIERTA, diferida]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingEditors.kt:144-169` y `RecetasViewModel.kt:91-92`: error de validación de `ShoppingItemDialog` emitido al `SnackbarHost` detrás del diálogo modal y mensaje `INVALID_SHOPPING_ITEM` sin mencionar el tope de `10.000.000` ni los límites de unidad/observaciones.

3. **[Baja — ABIERTA, diferida]** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:63` y `ShoppingListView.java:131,206,650`: la ayuda contextual F1 mantiene *«cualquiera puede añadir y marcar»* frente a la restricción `OWNER`/`ADMIN` del servidor, y los errores de carga/exportación siguen mostrando `ex.getMessage()` crudo.

4. **[Baja — ABIERTA, diferida]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:871-891` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:680-695`: «Compartir» en Android y «Exportar» en escritorio siguen omitiendo `note` (y formato de cantidad / unidad sin cantidad).

5. **[Baja — PARCIALMENTE RESUELTO]** `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md:176-179` y `CONTINUAR.md:7341-7354`: la especificación y `CONTINUAR.md` ya documentan con exactitud el margen de 30 s, la recuperación desde el principio en Android y los residuos. Queda únicamente actualizar el recuento de pruebas de `CONTINUAR.md:7352` (aún cita 191 Android / 164 escritorio y no los 244 backend / 170 escritorio / 193 Android de `a6c446f`) y trasladar la instrucción de sincronizar antes de actualizar a las notas de entrega del APK cuando se publique.

## Evaluación del diseño, coherencia multiplataforma, migración V21 y residuos

1. **Equivalencia con la rama anterior y convivencia con `main`:**
   - `equivalencia.txt` confirma que los commits de código `91fe2f0..fb06b48` son equivalentes (`=`) a los revisados en `feat-2026-12-18-lista-compra-cierre`, con cambios solo en los commits de coordinación del registro y relevo al rebasar sobre `main` (`6aca131`, que incluye `fix-2026-12-20-ws-expulsion`). No hay solapamiento de rutas con `chat`/`dm`/`presence` y los 244 tests de backend pasan juntos.

2. **Proporcionalidad y solidez de la solución del cursor (`acd7e20`):**
   - **Proporcionalidad:** `CURSOR_OVERLAP = Duration.ofSeconds(30)` en `SyncService.java:70,127` es **claramente proporcionado** para una aplicación familiar. Evita introducir secuencias globales o tablas de cambios en las 10 entidades sincronizadas, conserva el contrato `since: Instant` sin romper clientes existentes y cubre a la vez las 10 entidades para Android, escritorio e iOS.
   - **Coherencia entre plataformas:**
     - *Paginación:* `nextSince` se calcula sobre `updatedAt` de las filas y no sobre `serverTime`; los tres clientes solo guardan `serverTime` al completar el pull (`!hasMore`), así que el margen no introduce bucles de paginación.
     - *Idempotencia:* Android (Room `@Upsert`), escritorio (`SimpleCache.mergeById` / `IdMap.mergeById`) e iOS (`insertOrReplace*` en SQLDelight) absorben sin duplicados ni efectos secundarios las filas repetidas en los últimos 30 s.
     - *Red de seguridad en Android:* `baseVersions()`, `explainsConflict()` y `recoverFromConflict()` (`Repositories.kt:187-208,655-664`) cubren las 8 entidades que Android puede subir. En un 409 normal se queda en el pull incremental desde `cursor`; solo si ninguna página explica el conflicto (`!explained && cursor != null && sessionStore.userId == ownerUserId`) descarga desde el principio (`from = null`). En ambos casos, `withoutUnchangedPending` (`Repositories.kt:678-708`) y `mergePulledShopping` conservan los cambios locales pendientes que el servidor no tocó en recetas, despensa, favoritos, notas y compra, resolviendo solo las filas en conflicto real.
     - *Pruebas:* `SyncControllerTest.java:622-699` verifica tanto el commit tardío como el bloqueo real vía `pg_locks` (`someoneWaitsForThisTransaction` falla si la petición no llegó a esperar), y `ShoppingListRepositoryOfflineTest.kt:265-270` cubre los casos negativos de `restoreItem` (otra familia, lista borrada, cantidad inválida).

3. **Riesgos de la migración `V21` y del orden de despliegue:**
   - `V21__shopping_sync_version_starts_at_one.sql` solo actualiza filas con `sync_version = 0` fijando `sync_version = 1` y `updated_at = CURRENT_TIMESTAMP`, de modo que el pull incremental entregue la versión 1 a todos los clientes. En PostgreSQL todas las filas actualizadas en la transacción comparten el mismo `CURRENT_TIMESTAMP`; si una familia superase el límite de página (200) con filas en `0`, el caso degenerado de `SyncService.fetchSlice` (`SyncService.java:201-212`) entrega el grupo completo sin perder filas. El margen de 30 s absorbe además pequeñas desviaciones de reloj entre `CURRENT_TIMESTAMP` de PostgreSQL y `Instant.now()` de la JVM.
   - **Orden obligatorio de despliegue:** fusionar en `main` dispara automáticamente `.github/workflows/backend-ci-cd.yml` y despliega el backend + V21 en Hetzner. El APK nuevo **no debe distribuirse nunca antes** de verificar ese despliegue (con el servidor antiguo, un alta REST en escritorio seguiría saliendo con `sync_version = 0` y el Android nuevo la trataría como alta local pendiente, además de faltar `FOR UPDATE` y la protección contra resurrección de borrados).
   - **Transición de la familia:** antes de instalar el APK nuevo (que en su tarea de release deberá subir `versionCode`/`versionName` sobre `5` / `1.4.2`), cada familiar debe abrir su app actual con conexión y esperar a que sincronice, porque `MIGRATION_3_4` (`AppContainer.kt:116-121`) pasa a `LEGACY_SYNC_VERSION` las filas en versión `0` y no puede distinguir en Room v3 una copia limpia de un marcado hecho sin red.

4. **Juicio sobre los residuos declarados en `CONTINUAR.md:7345-7349`:**
   - **Escrituras que tarden más de 30 s en confirmarse:** **Aceptable.** 30 s supera en varios órdenes de magnitud las escrituras CRUD del servidor (y coincide con el `readTimeout` HTTP de 30 s de Android en `AppContainer.kt:57`). Si aun así ocurriera y causase un 409, `recoverFromConflict` desbloquea el cliente automáticamente con un pull desde el principio; en escritorio `ShoppingListView` lee listas y productos directamente por REST.
   - **Versiones de Android ya publicadas (posible pérdida de una edición sin subir si coinciden el margen de 30 s y un 409):** **Aceptable como riesgo transitorio.** Está descrito con honestidad exacta en `CONTINUAR.md:7347-7349`; exige la triple coincidencia en un APK antiguo (fila modificada en los 30 s previos al último cursor, editada después sin red en ese mismo móvil y acompañada en el mismo push por otro cambio que choca con 409) y desaparece en cuanto la familia instala el APK nuevo. Conviene no demorar la entrega del APK tras desplegar el backend.
   - **Sin prueba automática del cambio de escritorio (`ShoppingListView.java`):** **Aceptable.** El cambio es pequeño (15 líneas) y reutiliza `ShoppingListRepository.loadHistory` y `ShoppingSuggestions` ya cubiertos por los 170 tests de escritorio; montar TestFX/Monocle queda fuera de alcance. Debe validarse a mano en la ventana de escritorio (arranque con sesión persistida → «Lista de la compra» → «Nueva lista» → sugerencias y «Habituales») antes de distribuir un nuevo instalador.

## Hallazgos

No hay hallazgos bloqueantes (cero Crítica, cero Alta, cero Media). Se mantienen las reservas Bajas ya conocidas para tareas posteriores:

- [Severidad: Baja] `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingEditors.kt:144-169` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:91-92` — Al fallar la validación al pulsar «Guardar» en `ShoppingItemDialog` (p. ej. cantidad `>= 10.000.000`, posible con el tope de 12 caracteres en línea `152`), el aviso va al `SnackbarHost` del `Scaffold` principal detrás del diálogo modal y `INVALID_SHOPPING_ITEM` no indica el tope de `10.000.000` ni los límites de unidad/observaciones. — Mostrar el error dentro del propio diálogo (como escritorio en `ShoppingListView.java:432-470`) y detallar el límite máximo.

- [Severidad: Baja] `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:63` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:131,206,650` — La ayuda F1 de la compra dice *«cualquiera puede añadir y marcar»*, contradiciendo la restricción `OWNER`/`ADMIN` del backend (`ShoppingListService.java:263-270`), y los fallos de carga/exportación muestran `ex.getMessage()` sin traducir. — Alinear `HelpContent.java:63` con el permiso vigente (u ocultar controles de escritura cuando `!isAdmin()`) y reutilizar mensajes claros ante `ApiException.getHttpStatus() == 0`.

- [Severidad: Baja] `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:871-891` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:680-695` — «Compartir» en Android y «Exportar» en escritorio omiten `note` (y en Android `unit` sin `quantity`; en escritorio `Double.toString()` en vez de `formatQuantity`). — Reutilizar `shoppingDetail(...)` / `itemDetail(...)` al construir el texto compartido o exportado.

- [Severidad: Baja] `CONTINUAR.md:7352` — El recuento de pruebas todavía cita las cifras del 2026-12-17/18 (`158`/`191` Android, `164` escritorio, sin el total de backend) en lugar de los resultados vigentes sobre `a6c446f` (`244` backend, `170` escritorio y `193` Android en `tests.txt`). — Actualizar la línea en la siguiente edición documental tras integrar (sin invalidar ahora la evidencia de esta tarea) y trasladar a las notas del APK la instrucción previa de sincronizar con red antes de instalar encima.

## Validación ejecutada y no ejecutada

- **Ejecutada por Google Antigravity (solo lectura, sin comandos):**
  - Lectura íntegra de las entradas de `.superpowers/revision-1/`: `encargo-antigravity.md`, `diff-correccion.patch` (478 líneas), `equivalencia.txt` (51 commits comparados), `log.txt`, `tests.txt`, `scan.txt` y `evidencia.json`.
  - Lectura de los documentos de gobernanza y estado: `HANDOFF.md`, `.agents/review-ledger.yaml`, `CONTINUAR.md`, `docs/operations/modelos-multiagente.md`, `docs/operations/piloto-gobernanza.md`, `docs/operations/LECCIONES_OPERATIVAS.md`, `docs/operations/CONTEXTO_PERMANENTE_AGENTES.md`, `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md`, `docs/superpowers/plans/2026-12-17-lista-compra-manual.md` y el informe propio anterior `docs/operations/validation/feat-2026-12-18-lista-compra-cierre/antigravity.md`. No se leyó ningún informe de otro agente sobre `feat-2026-12-22-lista-compra-main`.
  - Contraste directo en el repositorio de `SyncService.java`, `SyncController.java`, `SyncPullResponse.java`, `SyncControllerTest.java`, `ShoppingListService.java`, `ShoppingListEntity.java`, `ShoppingListItemEntity.java`, `V21__shopping_sync_version_starts_at_one.sql`, `RecipeEntity.java`, `RecipeIngredientEntity.java`, `RecipeStepEntity.java`, `StockItemEntity.java`, `FamilyNoteEntity.java`, `FavoriteRecipeEntity.java`, `RecipeService.java`, `StockItemService.java`, `FamilyNoteService.java`, `FavoriteRecipeService.java`, `application.yml`, `.github/workflows/backend-ci-cd.yml`; en Android `AppContainer.kt`, `SessionStore.kt`, `HelpContent.kt`, `RecetasDatabase.kt`, `Entities.kt`, `Daos.kt`, `Repositories.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `RecetasApp.kt`, `ShoppingEditors.kt`, `build.gradle.kts`, `SyncRepositoryTest.kt` y `ShoppingListRepositoryOfflineTest.kt`; en escritorio `AppContext.java`, `AppSession.java`, `HelpContent.java`, `SimpleCache.java`, `ShoppingListRepository.java`, `StockRepository.java`, `SyncRepository.java`, `RecipeRepository.java`, `MainWindow.java`, `ShoppingListView.java` y `StockView.java`; y en iOS `SyncRepository.kt`.

- **Ejecutada por Claude Code (según `evidencia.json`, `tests.txt` y `scan.txt`, no ejecutada por Google Antigravity):**
  - Rojo previo sin la corrección: `SyncControllerTest.aChangeCommittedAfterAPullStillArrivesInTheNextOne` (1 fallo) y dos tests nuevos de `SyncRepositoryTest` (2 fallos).
  - Evidencia sobre `a6c446ff35644cbc6e0e9ae1675bb375d5c2e80e`:
    - `backend`: `mvn -B -f backend/pom.xml test` → `exit_code: 0` (`771758 ms`; `244` pruebas, 0 fallos, 0 errores, 0 omitidas).
    - `desktop`: `mvn -B -f desktop/pom.xml test` → `exit_code: 0` (`12129 ms`; `170` pruebas, 0 fallos, 0 errores, 1 omitida preexistente).
    - `android`: `gradle testDebugUnitTest --rerun-tasks` → `exit_code: 0` (`39873 ms`; `193` pruebas, 0 fallos) y `assembleDebug` correcto.
  - Seguridad (`scan.txt`, 2026-12-22 09:27:56): Semgrep 0 hallazgos (5 packs locales); TruffleHog 0 secretos verificados (3 falsos positivos conocidos `https://user:********@example.test` en tests y `LECCIONES_OPERATIVAS.md`).

- **No ejecutada por Google Antigravity:**
  - Ningún comando de terminal, compilación, suite de pruebas ni verificación en consola del SHA-256 del archivo de evidencia (entorno estrictamente de solo lectura).
  - Ningún escaneo propio con Semgrep, TruffleHog o comprobadores dinámicos.
  - Ninguna prueba manual en emulador Android, ventana JavaFX de escritorio ni migración real desde un APK v1.4.1/v1.4.2 contra PostgreSQL/Hetzner (sigue pendiente de ejecución manual con permiso del usuario).
  - No se leyó `herztner/` ni se creó, modificó ni borró ningún archivo.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
