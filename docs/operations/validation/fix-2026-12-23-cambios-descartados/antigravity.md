Commit: 301a39341a61a0054aa89a906f5859788c5acfd1
Evidencia-SHA256: 362b942f650520ac1f7c748a590edad6000947738805168301ffd8e1fa315602
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión independiente de diseño y riesgo (ronda 1 de 3) de `fix-2026-12-23-cambios-descartados` (`889fca97..301a3934`, sprint 2.3b, solo Android, con migración Room 5 a 6 y sin cambios de servidor ni de contrato). Revisión en solo lectura sobre `C:/tmp/w23b/.superpowers/revision-23/`, sin modificar archivos, ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** El diseño cumple el objetivo del sprint 2.3b de forma proporcionada y segura para una app familiar: guarda en Room únicamente el identificador, familia, tipo, nombre y resultado del descarte (sin contenido perdido y con aislamiento por familia y borrado al cerrar sesión), avisa de cambios descartados en recetas (incluidos ingredientes y pasos), despensa, notas, listas y productos excluyendo favoritos e igualdades, resuelve **R112** respetando la unidad junto a la cantidad, documenta el cierre sin código de **R33** e incorpora las pruebas **R160** y **R161**. Quedan cinco reservas no bloqueantes (**H170**, **H171** y **H172** de severidad **Media**; **H173** y **H174** de severidad **Baja**).

---

## Hallazgos (desde H170)

| ID | Severidad | Origen | Impide aprobar |
|---|---|---|---|
| H170 | Media | Introducido en 2.3b | No (aplazable) |
| H171 | Media | Introducido en 2.3b | No (aplazable) |
| H172 | Media | Introducido en 2.3b | No (aplazable) |
| H173 | Baja | Introducido en 2.3b | No (aplazable) |
| H174 | Baja | Documentación de coordinación (`docs/roadmap.md` y `HANDOFF.md`) | No (commit de cierre) |

### H170 — Media — Aviso falso en altas con respuesta perdida borradas por otra persona (recetas y listas), y aviso impreciso en descarga paginada

**No impide aprobar. Aplazable.**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:224-229, 928-954, 1086-1100`
- **Origen:** Introducido en 2.3b.
- **Escenario concreto:**
  1. **Aviso falso tras respuesta perdida de un alta sin reeditar:** una persona crea en Android una receta (`r-1`) con al menos un ingrediente (`i-1`) o paso (`s-1`) —o una lista de la compra (`l-1`) con un producto (`i-1`)—. La subida llega al servidor (versión 1), pero la respuesta se pierde: en Room tanto el padre como los hijos siguen con `syncVersion == 0L` y `createdAt == updatedAt`. La persona no vuelve a tocarlos. Después, otro miembro de la familia ve la receta o la lista y la borra (versión 2 en cascada). En la siguiente descarga:
     - En recetas (`Repositories.kt:934-943`), `mergePulled` y `discardedBy` devuelven correctamente `null` para `r-1`, `i-1` y `s-1` porque no se volvieron a tocar tras crearse, y actualizan `i-1`/`s-1` en Room a `syncVersion = 2`. Sin embargo, las líneas `945-950` comprueban las listas previas `pendingIngredients` y `pendingSteps` (leídas en `929-930` antes de aplicar el pull) y emiten un aviso falso `EDIT_OF_DELETED` (*«no se ha guardado tu cambio porque se borró en otro dispositivo»*), contradiciendo la regla de `discardedBy` (*«lo creado aquí que no se volvió a tocar llegó entero al servidor»*).
     - En listas de la compra (`Repositories.kt:1086-1091`), ocurre exactamente lo mismo porque `settleItemsOfDeletedList` y el chequeo `itemDao.findByList(list.id).any { it.syncVersion <= 0 }` se ejecutan antes de procesar `pulledItems`.
     - Con el mismo mecanismo, si el único pendiente local en una receta o lista era **borrar** un ingrediente, paso o producto (`deleted = true`) y otra persona borró la receta o lista entera, también se emite `EDIT_OF_DELETED` pese a que en ambos lados desaparece.
  2. **Descarga paginada de una receta borrada con ingrediente o paso editado:** si la persona solo editó un ingrediente (`i-1`, sin tocar la receta `r-1`) y otra persona borró `r-1`, un corte de página que traiga `i-1` borrado en la página 1 y `r-1` borrada en la página 2 descarta `i-1` en la página 1 (`changedInside += r-1`, `i-1` pasa a `syncVersion > 0`) y guarda un aviso `EDIT` porque `r-1` aún no está borrada en Room (`Repositories.kt:952-953`). Al llegar `r-1` borrada en la página 2, `pendingIngredients` ya está vacío y `947` no sobreescribe el aviso: la persona ve *«Receta «Tarta»: tu cambio no se ha guardado»* en lugar de que la receta se borró en otro dispositivo.
- **Propuesta mínima:**
  - En `applyPullPage:947`, comprobar solo los ingredientes/pasos que siguen pendientes y no borrados tras aplicar `pulledIngredients`/`pulledSteps` (o que produjeron descarte en `changedInside`), excluyendo los que llegaron en el propio pull con `syncVersion == 0L && createdAt == updatedAt` o `deleted == true`; y aplicar el mismo criterio a `applyPulledShopping:1087` tras contrastar los productos que vienen en `pulledItems`.
  - Cuando llegue una receta borrada en `applyPullPage`, si ya existe un aviso `EDIT` para ese `recipe.id` en `discarded_changes`, actualizarlo a `EDIT_OF_DELETED`.

### H171 — Media — El diálogo pasa el `StateFlow` en vivo a `acknowledgeDiscarded`: avisos recién llegados pueden olvidarse sin haberse leído

**No impide aprobar. Aplazable.**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:129-136, 449-453`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:940-947`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:414-419`
  - `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModelTest.kt:463-485`
- **Origen:** Introducido en 2.3b.
- **Escenario concreto:**
  1. `DiscardedChangeDao.forget(seen)` y `RecetasViewModel.acknowledgeDiscarded(shown)` están diseñados precisamente para olvidar solo los avisos que la persona tenía delante y no otros llegados entretanto (probado en `RecetasViewModelTest.kt:463-485`).
  2. Sin embargo, en `RecetasApp.kt:450-452`, `MainShell` pasa directamente la lista viva `discardedChanges` al callback:
     `DiscardedChangesDialog(discardedChanges) { viewModel.acknowledgeDiscarded(discardedChanges) }`.
  3. Al abrir la app con un aviso previo `A` en Room (dejado por `SyncWorker`), el diálogo aparece al instante mientras `LaunchedEffect(isLoggedIn)` lanza `viewModel.refresh()` en paralelo (`RecetasApp.kt:132`). Si ese `refresh()` (o un `SyncWorker` en segundo plano) escribe un segundo aviso `B` instantes antes de pulsar «Entendido» —o al final de una lista con scroll por debajo de la parte visible, o mientras una persona con TalkBack aún navega hacia el botón—, `MainShell` recompone la lambda con `[A, B]` y al pulsar «Entendido» se olvida también `B` sin que la persona haya podido leerlo.
- **Propuesta mínima:** Congelar el lote que muestra el diálogo (p. ej., capturar el primer lote no vacío en un estado del diálogo o en el `ViewModel` y mantenerlo fijo hasta que `forgetDiscarded` elimine exactamente ese lote de Room; si quedan avisos nuevos en `discardedChanges`, abrir el diálogo con el siguiente lote) y cubrirlo con una prueba de render en Compose.

### H172 — Media — El diálogo bloqueante encima de cualquier pantalla interrumpe el modo cocina y obliga a borrar todos los avisos a la vez

**No impide aprobar. Aplazable (sprint 3.1 o 3.2).**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:449-465`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/DiscardedChangesDialog.kt:17-30`
- **Origen:** Introducido en 2.3b.
- **Escenario concreto:**
  1. Exigir una acción explícita (que tocar fuera o pulsar «Atrás» no cierre ni borre el aviso) es proporcionado para no perder por accidente la noticia de que un cambio se descartó.
  2. Sin embargo, al montarse en `MainShell` por encima de todas las pantallas y ofrecer únicamente «Entendido» (que borra definitivamente los avisos), aparecen dos fricciones reales:
     - **Mientras se cocina o se edita un formulario:** si el trabajo periódico de `SyncWorker` (cada 30 min) o un `syncSoon` detecta un conflicto, el diálogo tapa inmediatamente el paso actual del modo cocina, un temporizador en marcha, un formulario a medio escribir o un chat. Para seguir cocinando la persona tiene que pulsar «Entendido» y perder la referencia de qué tenía que rehacer después.
     - **Con muchos avisos:** aunque el contenido tiene `verticalScroll` (`DiscardedChangesDialog.kt:23`) y mantiene visible «Entendido», no indica cuántos avisos hay ni ofrece posponer o copiar la lista. Si tras un fin de semana sin red se descartan 6 o 10 elementos, al pulsar «Entendido» para ir a rehacer el primero desaparecen todos los demás de la memoria de la app (que tampoco guarda el contenido perdido).
- **Propuesta mínima:** Añadir un botón secundario **«Más tarde»** (o **«Recordar luego»**) que oculte el diálogo durante el resto de la sesión —sin borrar `discarded_changes`— para volver a mostrarlo al reabrir la app (o diferir su aparición automática mientras esté activo el modo cocina), y mostrar el recuento cuando haya varios avisos.

### H173 — Baja — Claridad de textos, contexto de productos de la compra y detalles de accesibilidad en `DiscardedChangesDialog`

**No impide aprobar. Aplazable (sprint 3.2).**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/DiscardedChangesDialog.kt:17-45`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:506-517, 587-609`
  - `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/DiscardedChangesDialogTest.kt:1-25`
- **Origen:** Introducido en 2.3b.
- **Escenario concreto:**
  1. **Contradicción en la entradilla con `EDIT_OF_DELETED` y `DELETE`:** la entradilla fija dice siempre *«Se cambiaron a la vez en otro dispositivo de la familia y se ha quedado la otra versión. Si hace falta, vuelve a hacerlos.»*. Cuando el único aviso es `EDIT_OF_DELETED` (*«no se ha guardado tu cambio porque se borró en otro dispositivo»*), la entradilla habla de *«otra versión»* que no existe; cuando el único aviso es `DELETE` (*«no se ha borrado»*), el título *«Cambios que no se han guardado»* y *«vuelve a hacerlos»* resultan ligeramente forzados. (Si además ocurre tras un `403` para un `MEMBER` sin permiso de escritura —`Repositories.kt:1291-1298`—, *«vuelve a hacerlos»* le invita a repetir algo que no puede subir.)
  2. **Producto de la compra sin nombre de lista:** `SHOPPING_ITEM` muestra `Compra «Pan»: tu cambio no se ha guardado`. Si la familia tiene varias listas activas, la persona no sabe en qué lista estaba «Pan». Además, el diálogo usa `Despensa` mientras la pestaña y la barra superior siguen mostrando `Stock` / `Stock familiar` (`RecetasApp.kt:508, 594`).
  3. **Accesibilidad y prueba de UI:** `AlertDialog` deja `DialogProperties()` por defecto (`dismissOnBackPress = true, dismissOnClickOutside = true`) con `onDismissRequest = {}` en lugar de fijar `DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)`, lo que en Android 14+ (gesto de vuelta predictivo) y en el gesto «Atrás» de TalkBack hace que el sistema intente cerrar el diálogo en vacío sin indicarlo como no cancelable. El título tampoco lleva `Modifier.semantics { heading() }` (a diferencia de `RecetasApp.kt:515`), y `DiscardedChangesDialogTest.kt` solo prueba `description()` en unidad, sin renderizar `DiscardedChangesDialog` en Compose.
- **Propuesta mínima:** Ajustar la entradilla a una fórmula válida para ediciones, borrados y elementos eliminados (p. ej., *«Mientras tanto hubo otro cambio en la familia sobre estos elementos y se ha quedado el estado del servidor. Revísalos por si hace falta repetir algo.»*); indicar `Producto «Pan»` (y, si se amplía la entidad en el futuro, la lista a la que pertenece); fijar `properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)` y `Modifier.semantics { heading() }` en el título; y añadir una prueba de Compose en `DiscardedChangesDialogTest.kt`.

### H174 — Baja — `docs/roadmap.md` contradice el código y `HANDOFF.md` en la decisión sobre R33

**No impide aprobar. Corregible en el commit de cierre (fuera de `owned_paths`).**

- **Ubicación:**
  - `docs/roadmap.md:21`
  - `HANDOFF.md:13-14, 18-20`
  - `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/RecipeSaveTest.kt:436-457`
- **Origen:** Documentación de coordinación (`docs/roadmap.md` no está en `owned_paths`).
- **Escenario concreto:**
  1. `docs/roadmap.md:21` describe el sprint 2.3b como *«no volver a subir lo que se descartó al borrar la receta (R33)»*. Sin embargo, la decisión adoptada en 2.3b (`HANDOFF.md:19-20`) y verificada en `RecipeSaveTest.kt:436-457` es la contraria: no cambiar el comportamiento del 2.2 y **sí** conservar y volver a subir lo editado dentro de la receta si el servidor rechaza el borrado (además de avisar con `DELETE`), para no perder el trabajo de la persona.
  2. La misma fila de `docs/roadmap.md:21` cita solo *«un dato de un ingrediente»* para R112, omitiendo que también cubre los pasos y que cantidad y unidad van juntas.
  3. Detalle menor en `HANDOFF.md:14`: dice *«Al entrar en la aplicación, un diálogo dice…»*, cuando en `RecetasApp.kt:449-453` el diálogo sale de inmediato sobre cualquier pantalla abierta en cuanto termina la sincronización, no solo al entrar.
- **Propuesta mínima:** Al cerrar el sprint 2.3b, actualizar `docs/roadmap.md:21` para reflejar el cierre sin código de R33 y el alcance completo de R112 (ingredientes, pasos y cantidad+unidad), y precisar en `HANDOFF.md` que el diálogo se muestra sobre cualquier pantalla activa.

---

## Valoración por criterios de diseño y riesgo

- **Comprensión para la familia y avisos que faltan o sobran:**
  - En los casos habituales (edición concurrente, edición sobre algo borrado, borrado sobre algo editado, lista o receta borrada con contenido pendiente), la persona ve en lenguaje cotidiano qué elemento se vio afectado y qué ocurrió, sin jerga técnica.
  - Se evita el ruido innecesario: no se avisa si ambos dispositivos guardaron el mismo contenido (`contentDigest()`), si ambos borraron lo mismo, ni por favoritos (decisión proporcionada: un corazón se vuelve a tocar y no pierde texto). Ingredientes y pasos se agrupan en un único aviso de su receta (`notices.putIfAbsent`).
  - Las únicas brechas detectadas son los dos casos límite de **H170**, la ventana de llegada en vivo de **H171** y los matices de redacción y contexto de **H173**.
- **R112 (edición campo a campo de ingredientes y pasos) y R33:**
  - `editedContent` y `RecipeRepository.saveContent` (`Repositories.kt:324-359, 645-688`) mezclan campo a campo respetando lo que otra persona cambió con el formulario abierto —incluida `note`, que Android no edita— y tratan `quantity` + `unit` como un dato indivisible para evitar mezclas incoherentes (p. ej. `300` con `kg`). Bien probado en `RecipeSaveTest.kt:682-725`.
  - Mantener el comportamiento del 2.2 para **R33** es razonable ahora que la persona recibe además el aviso `Receta «...»: no se ha borrado`; solo falta alinear `docs/roadmap.md` (**H174**).
- **R160 y R161 (reservas de Codex del 2.2b):**
  - **R160** (`NewItemFormsRenderTest.kt:78-82`): comprueba los textos literales completos de cantidad y umbral sin depender de las constantes de producción.
  - **R161** (`FavoriteSyncSequencesTest.kt:145-154`): reproduce exactamente la secuencia de 5 pasos desde `REMOVED`, verifica `looksLikeOurLostMark() == false` y exige que se conserve la marca posterior de la otra persona.
- **Datos guardados en el teléfono, retención y aislamiento entre familias:**
  - `discarded_changes` (`Entities.kt:173-179`) guarda solo `id`, `familyId`, `kind`, `name` y `change`. No almacena contenido perdido, cuerpos de notas, ingredientes, pasos ni datos de sesión o cuenta.
  - Aislamiento por familia verificado: `DiscardedChangeDao.observe(familyId)` filtra por `familyId`, `SyncRepository.discardedChanges` usa `familyScopedListFlow`, y las escrituras en `applyPullPage` ocurren dentro de `transactor.run` tras comprobar `isCurrent(session)`.
  - Retención: las filas permanecen en SQLite hasta pulsar «Entendido» en esa familia, cerrar sesión (`wipeLocalCaches()` -> `clearAllTables()`), borrar cuenta, cambiar de servidor logueado o iniciar sesión con otra cuenta o servidor (`AuthRepository.login` -> `clearLocalData()`). Si la persona tiene avisos pendientes en una familia a la que no vuelve (o de la que la expulsan), quedan inactivos e invisibles en Room hasta cerrar sesión, con una huella mínima (a lo sumo una fila por `id` sin contenido).
- **Migración Room 5 → 6 y vuelta atrás:**
  - `MIGRATION_5_6` (`AppContainer.kt:136-140`) coincide exactamente con `Entities.kt:173-179` y el esquema exportado `6.json:806-841` (incluido el escape de `` `change` ``), y está registrada en `AppContainer.openDatabase` (común a la app y los widgets). Probada desde `5.json` en `DiscardedChangeTest.kt:196-217`.
  - Vuelta atrás: al no haberse publicado ninguna versión posterior a la 1.5.0 (Room 4) ni tocar servidor ni contratos, revertir este cambio antes de publicar no tiene impacto. Una vez publicada una versión con Room 6, no cabe bajar a una anterior sin desinstalar: cualquier marcha atrás requerirá una versión posterior (`versionCode` mayor y esquema >= 6), como ya advierte `HANDOFF.md:47`.

---

## Qué impide aprobar y qué pasa a tareas posteriores

- **Impide aprobar:** Nada.
- **Commit de cierre (fuera de `owned_paths`):** corregir `docs/roadmap.md:21` y precisar `HANDOFF.md:14` (**H174**).
- **Tareas posteriores (o una ronda rápida si se desea antes de 1.6.0):**
  - **H170** (avisos falsos tras respuesta perdida de altas borradas y actualización de `EDIT` a `EDIT_OF_DELETED` en descarga paginada) y **H171** (congelar el lote mostrado en `DiscardedChangesDialog` antes de olvidar).
  - **H172** (opción «Más tarde» / deferir en modo cocina y recuento con varios avisos) y **H173** (entradilla, `SHOPPING_ITEM`, `DialogProperties`, `heading()` y prueba de render Compose) en sprint 3.1/3.2.
  - Los residuos anteriores ya registrados en `HANDOFF.md` y `docs/roadmap.md` (sprint 2.3c, 3.1, 3.2, 6.2, e iOS por decisión del usuario).

---

## Validación

- **Ejecutada (inspección en solo lectura dentro de `C:/tmp/w23b/.superpowers/revision-23/`, sin ejecutar comandos):**
  - Lectura íntegra de `encargo-antigravity.md`, `diff-tarea.patch` (1.925 líneas, 17 archivos), `anterior-codex.md`, `anterior-antigravity.md`, `log.txt`, `evidencia.json` (`commit: 301a39341a61a0054aa89a906f5859788c5acfd1`, `base_commit: 889fca97f1bd0f9e3472a4ec5a9b356ab9fb8758`, correspondencia exacta de las 17 rutas en `owned_paths`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `446935 ms`), `tests.txt` (suma independiente comprobada sobre las 40 clases: **438 pruebas**, 0 omitidas, 0 fallos, 0 errores) y `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes).
  - Lectura completa de las fuentes relevantes en `fuentes/`: `AppContainer.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `Repositories.kt`, `DiscardedChangesDialog.kt`, `RecetasApp.kt`, `RecetasViewModel.kt`, `RecipeFormScreen.kt`, `SyncWorker.kt`, `DiscardedChangesDialogTest.kt`, `FavoriteSyncSequencesTest.kt`, `NewItemFormsRenderTest.kt`, `HANDOFF.md`, `roadmap.md`, más los tramos modificados y contextuales de `RecipeSaveTest.kt` y `RecetasViewModelTest.kt` (y `DiscardedChangeTest.kt` y `6.json` completos vía `diff-tarea.patch`).
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación del APK, las 38 mutaciones declaradas por el implementador, Semgrep, TruffleHog, `owasp-compliance-checker` ni el cálculo local del SHA-256 de `evidencia.json` (se toma el del encargo), por la restricción de solo lectura. No se emite un PASS automatizado de OWASP.
  - Según declara `HANDOFF.md:22, 46` y el encargo: no probado en emulador, móvil real, compilación release ni al actualizar desde la 1.5.0 instalada (Room 4 → 6). iOS queda fuera de ámbito por decisión del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

La solución del sprint 2.3b (avisos de cambios descartados con Room 6, R112, decisión de R33 y pruebas R160/R161) es sólida, aislada por familia y proporcionada, sin hallazgos bloqueantes; constan cinco reservas no bloqueantes (**H170** a **H174**), por lo que la ronda 1 de Antigravity cierra como **`APROBADA_CON_RESERVAS`**. Queda pendiente la ronda 1 de Codex.
