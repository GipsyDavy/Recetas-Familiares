Commit: 800114accdbee9bda784cb422a45794d346be102
Evidencia-SHA256: 2fc170cdc33ef5aa57714995d47c7a84520bd6fa1861a5fc7092785b96c303f3
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon xhigh]

## Dictamen de diseño y riesgo (ronda 3 de 3)

**Ningún hallazgo impide aprobar esta tarea.** La corrección de `R409` en `800114a` resuelve el único bloqueante que quedó en la ronda 2 sin añadir regresiones, deuda de esquema ni callejones sin salida para la persona. Además quedan cerrados `H324` (en `HANDOFF.md`) y `R413` (en el paquete de mutaciones), y retirada la captura errónea de `H325`. No se abren hallazgos nuevos a partir de `H326`; las reservas aplazables previas del rango completo (`H322`, `H323`, `H325` y `R410`–`R412`) siguen registradas para el sprint 6.2.

### 1. Qué introduce este cambio (`752b2ff..800114a`) frente a lo anterior (`f8ecd1f8..752b2ff`)

El escritorio no cambia en esta ronda. Todo el cambio de código en `800114a` se acota a Android y a `CONTINUAR.md`:

- **`Repositories.kt:1165-1169, 1175`:** `SyncRepository.hasPending(family: String? = null)` acepta familia explícita conservando el comportamiento previo para llamadas sin argumento (`family ?: sessionStore.familyId ?: return false`), y documenta en `syncUntilComplete` que devolver `true` no garantiza que todo haya subido tras un conflicto.
- **`RecetasViewModel.kt:128, 1008-1009`:** antes del `POST` de `generateFromMenu`, dentro de `asOneSession` y solo cuando `found == null` (no hay lista previa o se eligió «Crear otra»), comprueba `container.syncRepository.hasPending(family)` y detiene la generación con `NoMenuList(MENU_LIST_PENDING)`.
- **`MenuListAfterConflictTest.kt:1-212` y `MenuShoppingListTest.kt:196-215`:** cinco pruebas nuevas (cuatro con Room, `SyncRepository`, `MenuItemRepository`, `ShoppingListRepository` y `RecetasViewModel` reales frente a `RecetasApi` simulada, y una de flujo del ViewModel) que cubren: 409 con ingrediente pendiente y cambio de familia; 409 con borrado pendiente de la lista semanal y cambio de familia; doble 409 con aviso y generación posterior al resolverse; 409 recuperado en un solo intento; y ofrecimiento de la lista existente con bloqueo de «Crear otra» cuando queda algo pendiente.
- **`CONTINUAR.md:7629`:** documenta que tampoco se genera la lista si queda algo por subir (R409).

Verificación técnica de **R409**:
- `PendingSyncDao.observePending(familyId)` (`Daos.kt:387-402`) coincide exactamente con las 8 colas de `SyncRepository.readPendingBatch(familyId)` (`Repositories.kt:1214-1231`), filtradas siempre por `familyId` (sin contaminación desde otra familia) e incluyendo tanto altas/ediciones como borrados pendientes de `shopping_lists`, `recipes` y `recipe_ingredients`.
- Confirmado en `Repositories.kt:1869-1892`: `MenuItemRepository.assign` y `remove` escriben siempre en línea contra la API y nunca dejan filas pendientes en Room, por lo que su ausencia en `PendingSyncDao` es correcta.
- El orden de comprobaciones en `RecetasViewModel.kt:1004-1011` es adecuado: `syncUntilComplete(family)` → `hasRecipes(family, monday)` (evita pedir esperar por subidas si la semana ya quedó vacía) → `listOfWeek(family, monday)` (si la lista existe localmente, abrirla no depende de lo pendiente) → `hasPending(family)` (frena tanto el alta inicial como «Crear otra» si sigue quedando algo sin subir, incluido un borrado pendiente de la lista de esa semana) → `generateFromMenu` → segundo `syncUntilComplete(family)`.
- Las dos mutaciones dirigidas en `mutaciones/r409.txt` demuestran con `AssertionError` (sin errores de arnés) que quitar la comprobación hace fallar 4 pruebas y consultar `hasPending()` sin `family` hace fallar 3.

### 2. Qué entiende la persona con el aviso nuevo y si puede quedarse sin salida

- **Texto nuevo (`RecetasViewModel.kt:128`):** *«Aún quedan cambios por subir. Espera un momento y vuelve a pedir la lista.»*
  - Es claro, breve, sin jerga técnica (no habla de 409, lotes ni sincronización) y coherente con `MENU_LIST_INCOMPLETE` (*«Aún quedan cambios por descargar. Espera unos minutos y vuelve a pedir la lista.»*). Indica el motivo y la acción siguiente.
  - `_makingShoppingList` se libera en `finally` (`RecetasViewModel.kt:1029-1031`) antes de emitir `_userMessage`, así que el botón queda disponible de inmediato para reintentar.
- **Análisis de salida (¿puede quedarse bloqueada sin poder generar la lista?): No.**
  - Se han recorrido todas las salidas normales de `SyncRepository.pushThenPullLocked` (`Repositories.kt:1351-1432`) y las 8 tablas de `PendingSyncDao.observePending` (`Daos.kt:387-402`) frente a `applyAcks` (`Repositories.kt:1434-1518`) y `mergePulled` (`Repositories.kt:275-306`):
    1. **Doble 409 (dos choques consecutivos en el mismo intento):** `pushThenPullLocked` vuelve sin lanzar en `retry != null` (`Repositories.kt:1391`). Aunque `uploadPendingWhenOnline` (`RecetasViewModel.kt:829-849`) no encola un `SyncWorker` inmediato adicional cuando las filas pendientes ya estaban en `known` (y el periódico corre cada 30 min), seguir la propia indicación del aviso (*«vuelve a pedir la lista»*) invoca `syncUntilComplete(family)` de nuevo; `recoverFromConflict` (`Repositories.kt:942-952`) aplica la versión del servidor en cada fila en conflicto (con descarga completa `from = null` si la fila quedó detrás del cursor), por lo que converge y en el reintento la lista se genera.
    2. **Cambio de familia durante un 409:** `hasPending(family)` frena el `POST` y `stillHere()` evita mostrar el aviso en la familia nueva. Al volver a la primera familia, `enterFamily` ejecuta `refresh()` (`syncUntilComplete()`) y volver a pulsar el botón también sincroniza y genera la lista.
    3. **Edición local en otra pantalla mientras la operación estaba en curso** (o `unmarkedAfterwards` en `Repositories.kt:1065-1079`): `syncSoon`/`SyncWorker` o el siguiente toque en el botón sube ese cambio y el siguiente intento completa la lista.
    4. **Errores persistentes (400 no recuperable, 403 por pérdida de rol, 500 o falta de red):** `pushThenPullLocked` relanza la excepción; no producen `MENU_LIST_PENDING`, sino `MENU_LIST_FAILED`, `FORBIDDEN_SHOPPING` o `MENU_LIST_NEEDS_NETWORK`.
    5. **Cambio pendiente en una tabla ajena al menú** (p. ej. notas, despensa, favoritos o pasos): al reutilizar `PendingSyncDao.observePending(familyId)`, un doble 409 en esas tablas también pospondría una vez la generación. Es un compromiso conservador y quirúrgico (coherente con el lote atómico de `pushSync`, sin nuevo SQL ni cambios de esquema) y tampoco deja sin salida porque el reintento resuelve el lote entero.
  - **Nota sobre canal de aviso (preexistente):** `MENU_LIST_PENDING` viaja por `_userMessage` (`RecetasViewModel.kt:1033`), por lo que comparte la reserva ya aplazada `R410` (si otro aviso ocupaba el `SnackbarHost` y se cambia de familia antes de mostrarse).

### 3. Coherencia de la documentación con el código

- **`CONTINUAR.md:7623-7647`:** fiel al código en Android (incluido el añadido de R409 en la línea 7629), escritorio y reservas del 3.2.
- **`HANDOFF.md:13-27`:** preciso y actualizado. Cierra **`H324`** en la línea 16 (*«Al cambiar de familia o de sesión no se abre ni se dice nada. Si aún no se había pedido, no se hace; salvo en Android al cambiar solo de familia, que se termina en la primera (H324).»*), recoge `R409` en la línea 14 y lista correctamente las reservas aplazadas al 6.2 (`H322`, `H323`, `H325`, `R410`–`R412`). Única observación menor (no requiere hallazgo): la línea 23 agrupa «sin repetir, porque el escritorio no cambia» junto a los «108 errores a propósito de 108», cuando 70 de esos 108 eran de Android y no se repitieron porque en Android solo cambiaron las dos líneas de R409 (probadas aparte en `mutaciones/r409.txt`, como sí explica el encargo).
- **`DESIGN.md`, `docs/roadmap.md`, `HelpContent.kt` y `HelpContent.java`:** sin cambios desde la ronda 2; siguen coincidiendo con el código.
- **`mutaciones/LEEME.txt` y `mutaciones/errores-en-vez-de-fallos.txt`:** cierran **`R413`**. Se adjuntan `MemPrefs.java`, `envb.sh` y `paralelo.gradle`, se documenta cómo generar `w4-cp.txt` y se aporta la traza completa de las dos variantes con `ERROR!` de la ronda 2 (`R402 no lo vuelve a leer` falla por `ApiException: Las listas han cambiado mientras se leían` cuando las pruebas esperan éxito tras reintento; `crea aunque cambie` falla por timeout al intentar salir a la red cuando la prueba prohíbe peticiones). La captura en modo oscuro de `H325` consta retirada.

### 4. Estado del rango completo (`f8ecd1f8..800114a`)

- **Cerrados en el rango:** todos los bloqueantes y hallazgos de la ronda 1 (`H313`–`H321`, `R400`–`R408`), las reservas del 3.2 incluidas en el alcance (`R396`–`R399`, `H312`, `H260`, `H261`), y en esta ronda 3 **`R409`**, **`R413`** y **`H324`**.
- **Sin cambios en el aislamiento ni en la sesión respecto a la ronda 2:** en Android `asOneSession` protege todo el flujo y `hasPending(family)` / `syncUntilComplete(family)` / `hasRecipes(family, monday)` / `listOfWeek(family, monday)` operan siempre sobre la familia capturada; en escritorio el código no cambia y `Scope` + `api.as(scope.account())` mantienen protegidas la lectura decisoria y las dos altas (`generateFromMenu` y `createList`).

---

## Hallazgos

### Qué impide aprobar y qué puede ir a una tarea posterior

- **Impiden aprobar:** Ninguno.
- **Hallazgos nuevos desde `H326`:** Ninguno.
- **Reservas abiertas anteriores a este cambio (de `f8ecd1f8..752b2ff`, aplazables y ya registradas en `HANDOFF.md:24-25` para el sprint 6.2):**
  - **R410** (Media, Android, ronda 2 Codex): un aviso de la lista ya encolado en `_userMessage` (incluido el nuevo `MENU_LIST_PENDING`) puede verse tras cambiar de familia si otro aviso ocupaba el `SnackbarHost`.
  - **R411** (Media, Android, ronda 2 Codex): si la sincronización previa abre `DiscardedChangesDialog`, la lista puede abrir Compra o preguntar por detrás.
  - **R412** (Baja, escritorio, ronda 2 Codex): con un solo carácter en el buscador global, `activeView` sigue en `"menu"` y al acabar la generación se puede limpiar o abrir la pregunta.
  - **H322** (Baja, escritorio, ronda 2 Antigravity): `MenuRepository.loadForWeek` dentro de `weekList` aún no usa `scope`/`api.as`, y `loadAllForSure` no corta antes si `generation` ya cambió.
  - **H323** (Baja, escritorio, ronda 2 Antigravity): `tellAboutList` escribe en `statusLabel` con `RecipePicker` o `confirmRemove` abiertos (donde `change()` lo sobreescribe al confirmar) y los avisos en `statusBar` no se limpian después.
  - **H325** (Baja, evidencia visual, ronda 2 Antigravity): retirada la captura errónea del diálogo de escritorio en modo oscuro; queda pendiente su verificación visual real en modo oscuro.

---

## Validación ejecutada y no ejecutada

- **Revisado directamente en esta sesión (solo lectura dentro de `.superpowers/revision-70r3/`, sin ejecutar comandos ni modificar archivos):**
  - `diff-correccion.patch` completo (`752b2ff..800114a`) y `diff-tarea.patch` completo (`f8ecd1f8..800114a`), verificando que las 38 rutas modificadas coinciden una a una con `scope.owned_paths` en `evidencia.json` (`commit: 800114accdbee9bda784cb422a45794d346be102`, perfiles `desktop` y `android` con `exit_code: 0`) y con `log.txt`.
  - Recuento verificado línea por línea en `tests.txt`:
    - Android: **821** pruebas en 57 clases, 0 omitidas, 0 fallos, 0 errores (+5 respecto a ronda 2: 4 en `MenuListAfterConflictTest` y 1 en `MenuShoppingListTest`).
    - Escritorio: **349** pruebas en 49 clases, 1 omitida (`TokenVaultTest`), 0 fallos, 0 errores (sin cambios).
  - `scan.txt` (ejecutado el `2027-01-01 09:20:41`, posterior a `800114a`): Semgrep 0 hallazgos (5 packs locales), TruffleHog 3 coincidencias no verificadas en `example.test` fuera del diff, 0 bloqueantes.
  - `mutaciones/r409.txt` (2/2 mutaciones de R409 detectadas por `AssertionError`: 4 fallos al quitar `hasPending` y 3 fallos al quitar el parámetro `family`; 20/20 en verde con el arreglo), `mutaciones/errores-en-vez-de-fallos.txt`, `mutaciones/LEEME.txt`, `mutaciones/MemPrefs.java`, `mutaciones/envb.sh`, `mutaciones/paralelo.gradle`, `mutaciones/errores.mjs`, `mutaciones/android.mjs`, `mutaciones/escritorio.mjs` y `mutaciones/resultados.txt`.
  - Lectura de fuentes completas en `fuentes/`: `Repositories.kt`, `RecetasViewModel.kt`, `Daos.kt`, `RecetasApp.kt`, `MenuScreen.kt`, `AppContainer.kt`, `SessionStore.kt`, `SessionCallFactory.kt`, `SharedComposables.kt`, `ChatScreen.kt`, `ConversationsScreen.kt`, `MenuListAfterConflictTest.kt`, `MenuShoppingListTest.kt`, `MenuShoppingScreenTest.kt`, `SyncRepositoryTest.kt`, `ShoppingListService.java`, `ShoppingListController.java`, `HelpContent.kt`, `HelpContent.java`, `HANDOFF.md`, `CONTINUAR.md`, `DESIGN.md` y `roadmap.md`.
- **No ejecutado ni verificado directamente por este revisor:**
  - Ejecución directa de Gradle, Maven, Semgrep, TruffleHog, `validate-review-ledger.mjs`, arneses JavaFX, mutaciones ni recálculo local del SHA-256 de `evidencia.json` (sesión de solo lectura sin comandos).
  - Reejecución de las 108 mutaciones de la ronda 2 ni de las 650 comprobaciones generales y 95 de compra con ventana real (declaradas de la ronda 2 sobre `752b2ff`).
  - Verificación visual real del diálogo de escritorio en modo oscuro (`H325`), y archivos fuera del paquete entregado (`AuthInterceptor.kt`, `DiscardedChangesDialog.kt`, `AppContext.java`, `DialogStyler.java`, `ThemeManager.java`, `PrivateChatScreen.kt`).
  - Pruebas ya declaradas como no realizadas por el implementador: teléfono real, Android 15 o posterior, TalkBack, versión de publicación, instalador del escritorio, servidor de producción y recorrido reciente en emulador (el último es del 24-12, anterior a los últimos arreglos).

**Revisiones pendientes:** ronda 3 de Codex (si aún no se ha cerrado). Por parte de Google Antigravity, dictamen final de ronda 3 favorable (`APROBADA_CON_RESERVAS`, 0 bloqueantes).
