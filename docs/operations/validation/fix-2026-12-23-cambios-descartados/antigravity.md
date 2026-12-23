Commit: abc9da676c957c09bb99de10a695b0dafca4f92f
Evidencia-SHA256: 11ba96c6430514274b8c0aac0c6c1cbd68bf2e6424ef40535c6e8f51b4f5b052
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión independiente de diseño y riesgo (ronda 2 de 3) de `fix-2026-12-23-cambios-descartados` (`889fca97f1bd0f9e3472a4ec5a9b356ab9fb8758..abc9da676c957c09bb99de10a695b0dafca4f92f`, correcciones desde `301a3934` en `diff-correccion.patch`; sprint 2.3b, solo Android, Room 5 a 6, sin cambios de servidor ni de contrato). Revisión en solo lectura, sin modificar archivos, ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** Las correcciones de la ronda 2 cierran los cuatro bloqueantes de Codex (**R180**–**R183**), sus reservas **R184** y **R186**, y en lo esencial todas las reservas de Antigravity de la ronda 1 (**H170**–**H173**, más la precisión de `HANDOFF.md` de **H174**), sin introducir regresiones de aislamiento familiar, integridad de sesión ni migración Room 5→6. Quedan tres reservas menores de severidad **Baja** (**H180**, **H181** y **H182**), todas no bloqueantes y aplazables (o previstas ya en el commit de cierre).

---

## Estado de los hallazgos de la ronda 1

| ID ronda 1 | Estado en `abc9da67` | Verificación en el código |
|---|---|---|
| **H170** (Media) / **R183**, **R184** | **Resuelto** (con residuo documentado y matiz **H181**) | `isLostWithParent(arrived)` (`Repositories.kt:232-233`) excluye altas con respuesta perdida sin reeditar que llegan borradas en la descarga y borrados locales pendientes (`Repositories.kt:957-958, 1112`; `DiscardedChangeTest.kt:355-380`; `RecipeSaveTest.kt:485-504`). La consolidación entre páginas iguala el resultado en los tres órdenes para listas/productos y recetas/contenido (`Repositories.kt:959, 965, 998, 1094-1125`; `DiscardedChangeTest.kt:219-331`). Los residuos inevitables por descarga interrumpida entre páginas o borrado de padre en página anterior al alta están declarados con honestidad en `HANDOFF.md:30-31`. |
| **H171** (Media) / **R180**, **R181**, **R182** | **Resuelto** | `DiscardedChanges` (`DiscardedChangesDialog.kt:28-44`) filtra por `it.familyId == activeFamilyId`, reinicia el lote al cambiar de familia, congela `batch` mientras se lee y entrega la referencia inmutable `shown` a `onAcknowledge`. Cada aviso recibe un `occurrence` UUID propio (`Entities.kt:180`, `AppContainer.kt:138`, `6.json:833-838`, `Repositories.kt:924`) y se borra por `occurrence` (`Daos.kt:418`). Cubierto con pruebas unitarias y de Compose (`DiscardedChangeTest.kt:203-216`, `DiscardedChangesDialogTest.kt:47-91`). |
| **H172** (Media) | **Resuelto en lo esencial** (matiz **H180**) | Se añade el botón **«Más tarde»** (`DiscardedChangesDialog.kt:61`), que oculta el lote mostrado sin borrarlo de Room y deja salir avisos nuevos que lleguen después (`DiscardedChangesDialogTest.kt:94-105`), permitiendo seguir cocinando o rehacer cambios. Quedan el ciclo de vida en `remember` ante giro/segundo plano y el recuento con muchos avisos (**H180**). |
| **H173** (Baja) | **Resuelto en lo esencial** (residuo declarado) | Entradilla válida para ediciones, borrados y elementos eliminados (`DiscardedChangesDialog.kt:55`), etiquetas «Lista de la compra» y «Producto de la compra» (`DiscardedChangesDialog.kt:70-71`), `DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)` (`DiscardedChangesDialog.kt:51`), `Modifier.semantics { heading() }` en el título (`DiscardedChangesDialog.kt:52`) y cuatro pruebas de Compose en `DiscardedChangesDialogTest.kt`. Sigue fuera del aviso en qué lista estaba el producto (residuo declarado en `HANDOFF.md:32`) y la coexistencia preexistente entre «Despensa» y «Stock» (`RecetasApp.kt:508, 594`). |
| **H174** (Baja) | **Parcial** (pasa a **H182**) | `HANDOFF.md:13-14` ya corrige *"Al entrar en la aplicación"* por *"En cuanto se sabe, un diálogo dice, sobre la pantalla que haya"*. Falta `docs/roadmap.md:21`, previsto en el commit de cierre (fuera de `owned_paths`). |
| **R185** (Media, Codex) | **Residuo declarado** | Documentado en `HANDOFF.md:29` (cambios de la 1.4 o anterior sin versión base). Comportamiento anterior al sprint. |
| **R186** (Baja, Codex) | **Resuelto** | `DiscardedChangeTest.kt:383-394` fuerza un fallo `BEFORE INSERT` en `discarded_changes` y comprueba reversión conjunta de datos y cursor. |

---

## Hallazgos (desde H180)

| ID | Severidad | Origen | Impide aprobar |
|---|---|---|---|
| H180 | Baja | Introducido en la corrección de la ronda 2 (`DiscardedChangesDialog.kt`) | No (aplazable al sprint 3.1) |
| H181 | Baja | Introducido en la corrección de la ronda 2 (`Repositories.kt`) | No (aplazable) |
| H182 | Baja | Documentación de coordinación (`docs/roadmap.md`, seguimiento de H174) | No (commit de cierre) |

### H180 — Baja — Ciclo de vida de «Más tarde» en `remember` (giro de pantalla y segundo plano) y falta de recuento con muchos avisos

**No impide aprobar. Aplazable al sprint 3.1.**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/DiscardedChangesDialog.kt:32, 52-61`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:717`
  - `HANDOFF.md:14`
- **Origen:** Introducido en la corrección de la ronda 2 (implementación de H172).
- **Escenario concreto:**
  1. **Giro de pantalla y segundo plano:** `postponed` se guarda con `remember { mutableStateOf(emptySet<String>()) }` (`DiscardedChangesDialog.kt:32`), ligado al ciclo de vida de la composición y no al de la sesión ni a `RecetasViewModel`. Como al girar el móvil la pantalla se vuelve a crear (`RecetasViewModel.kt:717`, pendiente de sprint 3.1 en `docs/roadmap.md:24`), quien pulse «Más tarde» para seguir cocinando o rehacer una receta y gire el teléfono verá reaparecer de inmediato el diálogo bloqueante con los mismos avisos. A la inversa, si sale de la app con el botón Inicio (o con «Atrás» en Android 12+, que pasa la actividad a segundo plano sin destruirla) y vuelve a abrirla mientras el proceso siga en memoria, `remember` conserva `postponed` y los avisos no reaparecen hasta que el sistema cierra el proceso o se cierra desde aplicaciones recientes (aunque siguen seguros en Room y nunca se pierden).
  2. **Muchos avisos sin recuento:** el título fijo `"Cambios que no se han guardado"` y `Column(Modifier.verticalScroll(rememberScrollState()))` (`DiscardedChangesDialog.kt:52-57`) no muestran cuántos avisos hay en el lote ni barra de desplazamiento visible por defecto. Con 8 o 10 avisos tras varios días sin red, quien pulse «Entendido» tras leer los visibles olvida el lote completo, incluidos los que quedaban ocultos por debajo del pliegue.
- **Propuesta mínima:** En el sprint 3.1 (junto con el resto de estado que sobrevive al giro), mover `postponed` a `RecetasViewModel` (limpiándolo en `logout()`, `saveServerBaseUrl()` y `resetServerBaseUrl()` —o vaciándolo al volver de segundo plano si se busca que reaparezca al reabrir sin cerrar el proceso—) y mostrar el recuento cuando `changes.size > 1` (p. ej., `"Cambios que no se han guardado (${changes.size})"`).

### H181 — Baja — Un borrado posterior de una receta convierte un aviso `EDIT` previo sin leer en `EDIT_OF_DELETED` y reactiva «Más tarde»

**No impide aprobar. Aplazable.**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:950-966`
  - Contraste: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1109-1113` y `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/DiscardedChangeTest.kt:252-263`
- **Origen:** Introducido en la corrección de la ronda 2 (consolidación paginada de H170.2).
- **Escenario concreto:**
  1. En una sincronización anterior, la persona editó la receta «Tarta» (o un ingrediente) y perdió contra otra edición con la receta viva: Room guarda `(r-1, RECIPE, "Tarta", EDIT, occ-1)`. La persona todavía no lo ha confirmado o pulsó «Más tarde».
  2. En una sincronización posterior, sin cambios pendientes en este teléfono, otra persona borra «Tarta».
  3. `Repositories.kt:959` comprueba `database.discardedChangeDao().findByIds(listOf(recipe.id)).any { it.change == DiscardedChange.EDIT }` sin distinguir si ese `EDIT` provino de una página anterior de la misma descarga (un ingrediente o paso borrado en cascada en la página 1) o de un conflicto previo sobre la receta viva.
  4. Como resultado, sustituye el aviso por `(r-1, RECIPE, "Tarta", EDIT_OF_DELETED, occ-2)` con una nueva `occurrence`: atribuye el descarte anterior al borrado y, si `occ-1` estaba pospuesto con «Más tarde», vuelve a abrir el diálogo. En cambio, para listas de la compra (`Repositories.kt:1110`, probado en `DiscardedChangeTest.kt:252-263`), borrar después la lista no altera un aviso `EDIT` previo de un producto porque solo consolida `EDIT_OF_DELETED`.
- **Propuesta mínima:** Aplazable (en la práctica, informar de que la receta ya se borró evita buscarla en vano). Si se quiere igualar el criterio con las listas de la compra, mantener en `pullOnce` un conjunto en memoria (análogo a `restored`) con los `recipeId` cuyo contenido se descartó como `EDIT_OF_DELETED` en páginas anteriores de la misma descarga, en lugar de consultar cualquier `EDIT` persistido.

### H182 — Baja — `docs/roadmap.md:21` sigue contradiciendo el código y `HANDOFF.md` en R33 y R112

**No impide aprobar. Previsto en el commit de cierre (fuera de `owned_paths`).**

- **Ubicación:**
  - `docs/roadmap.md:21`
  - `HANDOFF.md:14, 19-21`
  - `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/RecipeSaveTest.kt:436-457`
- **Origen:** Documentación de coordinación anterior a este commit (H174 de ronda 1, ya previsto para el commit de cierre según el encargo).
- **Escenario concreto:** `docs/roadmap.md:21` sigue describiendo el 2.3b como *"no volver a subir lo que se descartó al borrar la receta (R33); y que cambiar un dato de un ingrediente no pise los demás (R112)"*, mientras que el código y `HANDOFF.md:19-21` mantienen el comportamiento del 2.2 para R33 (sí conservar y volver a subir lo editado dentro de la receta) y cubren en R112 tanto ingredientes como pasos con cantidad y unidad juntas. Adicionalmente, en `HANDOFF.md:14`, la precisión sobre «Más tarde» (*"vuelve a salir al abrir la aplicación"*) depende de que el proceso se cierre o se gire la pantalla mientras `postponed` viva en `remember` (**H180**).
- **Propuesta mínima:** Actualizar `docs/roadmap.md:21` en el commit de cierre tal como ya indica el encargo.

---

## Valoración por criterios de diseño y riesgo

- **Comprensión para la familia y avisos que faltan, sobran o confunden:**
  - La entradilla (*«En otro dispositivo de la familia se cambió o se borró lo mismo, y ha quedado eso. Revísalo por si tienes que repetir algo.»*) encaja con los tres tipos de descarte (`EDIT`, `EDIT_OF_DELETED`, `DELETE`). Las etiquetas «Lista de la compra» y «Producto de la compra» eliminan la ambigüedad anterior.
  - Se evitan falsos avisos en igualdades, borrados coincidentes, favoritos, borrados locales de ingredientes/pasos/productos de un padre borrado y altas con respuesta perdida sin reeditar (salvo el caso límite de página anterior ya documentado en `HANDOFF.md:30`). También se evita renovar un aviso ya dado en descargas repetidas (`DiscardedChangeTest.kt:301-315`) y que un aviso `DELETE` sin leer tape otro cambio posterior dentro de la misma receta o lista (`DiscardedChangeTest.kt:334-352`).
  - Quedan únicamente los residuos ya conocidos (`HANDOFF.md:29-32`: R185, borrado en página anterior a un alta llegada, corte entre páginas, producto sin nombre de lista) y el matiz menor **H181**.
- **Proporcionalidad del diálogo con «Entendido» y «Más tarde» (muchos avisos y modo cocina):**
  - El equilibrio es adecuado para una app familiar: no se cierra por error al tocar fuera ni con «Atrás» (`DialogProperties` explícitas), «Entendido» olvida exactamente el lote mostrado (por `occurrence`), y «Más tarde» permite despejar la pantalla al instante mientras se cocina o se rehacen cambios sin perder la lista de Room. Con muchos avisos, `verticalScroll` mantiene visibles ambos botones; solo falta el recuento y estabilizar `postponed` ante giros (**H180**).
- **Accesibilidad:**
  - `DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)` evita el intento en vacío de cierre en gesto predictivo y TalkBack; `Modifier.semantics { heading() }` marca el título como encabezado; cada aviso es un nodo `Text` independiente con botones `TextButton` de Material 3. Las 4 pruebas Compose en `DiscardedChangesDialogTest.kt` validan el comportamiento observable del diálogo.
- **Datos guardados en el teléfono, retención y aislamiento entre familias:**
  - `discarded_changes` (`Entities.kt:173-181`, `AppContainer.kt:138`, `6.json:799-845`) añade únicamente `occurrence TEXT NOT NULL` (UUID aleatorio), sin almacenar contenido perdido ni datos sensibles adicionales. Los tres artefactos del esquema coinciden exactamente (`identityHash`: `2aa60c923ead32189c7f18096cf1e1a6`) y `MIGRATION_5_6` pasa la prueba desde `5.json` (`DiscardedChangeTest.kt:396-417`).
  - Aislamiento reforzado en capa SQL (`WHERE familyId = :familyId`), en escritura transaccional tras `isCurrent(session)` (`Repositories.kt:915`), en presentación (`it.familyId == activeFamilyId` y clave `activeFamilyId` en `DiscardedChangesDialog.kt:33-34`) y en borrado por `occurrence` único (`Daos.kt:418`).
  - Retención: persiste en Room hasta pulsar «Entendido», cerrar sesión (`wipeLocalCaches()` → `clearAllTables()`), borrar la cuenta, cambiar de servidor logueado o iniciar sesión con otra cuenta o servidor.
- **Vuelta atrás:**
  - Sin cambios de servidor ni de contrato y sin versión de Android publicada después de la 1.5.0 (Room 4): fusionar en `main` no despliega nada y revertir antes de publicar no tiene impacto. Una vez publicada una versión con Room 6, volver atrás exige una versión posterior con `versionCode` mayor y esquema >= 6 (`HANDOFF.md:48`).
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` refleja con precisión el código actual y sus residuos (incluida la corrección sobre cuándo aparece el diálogo y la lista de residuos de la ronda 2), con el único matiz menor de **H180**. `docs/roadmap.md:21` queda pendiente para el commit de cierre (**H182**).

---

## Qué impide aprobar y qué pasa a tareas posteriores

- **Impide aprobar:** Nada.
- **Commit de cierre (fuera de `owned_paths`):** actualizar `docs/roadmap.md:21` (**H182**).
- **Tareas posteriores (aplazables):**
  - **H180** (mover `postponed` a `RecetasViewModel` y mostrar recuento cuando haya varios avisos) en sprint 3.1.
  - **H181** (distinguir en `applyPullPage` un `EDIT` previo de una receta viva frente a uno de página anterior en borrado) si se toca `SyncRepository` más adelante.
  - Residuos ya registrados en `HANDOFF.md:29-32`: R185, nombre de lista en avisos de productos (H173), corte entre páginas y borrado en página anterior a un alta llegada.

---

## Validación

- **Ejecutada (inspección en solo lectura dentro de `C:/tmp/w23b/.superpowers/revision-24/`, sin ejecutar comandos):**
  - Lectura íntegra de `encargo-antigravity.md`, `ronda1-antigravity.md`, `ronda1-codex.md`, `diff-correccion.patch` (862 líneas), `log.txt`, `evidencia.json` (`commit: abc9da676c957c09bb99de10a695b0dafca4f92f`, `base_commit: 889fca97f1bd0f9e3472a4ec5a9b356ab9fb8758`, 17 rutas en `owned_paths`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `223091 ms`), `tests.txt` (suma independiente comprobada sobre las 40 suites: **453 pruebas**, 0 omitidas, 0 fallos, 0 errores; +15 respecto a ronda 1: +11 en `DiscardedChangeTest` y +4 en `DiscardedChangesDialogTest`) y `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes).
  - Lectura completa de los archivos afectados en `fuentes/`: `AppContainer.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `Repositories.kt`, `DiscardedChangesDialog.kt`, `DiscardedChangesDialogTest.kt`, `DiscardedChangeTest.kt`, `FavoriteSyncSequencesTest.kt`, `NewItemFormsRenderTest.kt`, `SyncWorker.kt`, `HANDOFF.md`, `roadmap.md`, así como `6.json` (tabla `discarded_changes` e `identityHash`) y los tramos relevantes de `RecetasApp.kt`, `RecetasViewModel.kt`, `RecetasViewModelTest.kt` y `RecipeSaveTest.kt`.
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación del APK, las 59 pruebas de mutación declaradas en el encargo, Semgrep, TruffleHog, comprobación automatizada de cumplimiento OWASP ni el cálculo local del SHA-256 de `evidencia.json` (se usa el valor suministrado en el encargo), por la restricción de solo lectura. No se emite un PASS automatizado de OWASP.
  - Según consta en `HANDOFF.md:23, 47` y el encargo: no probado en emulador, móvil real, compilación release ni al actualizar desde la 1.5.0 instalada (Room 4 → 6). iOS queda fuera de ámbito por decisión del usuario.

**Revisiones pendientes:** ronda 2 de Codex sobre `abc9da676c957c09bb99de10a695b0dafca4f92f` (la ronda 2 de Google Antigravity queda completada con veredicto favorable).

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Cierre de la ronda 2 de Antigravity: los bloqueantes de ronda 1 y las reservas H170–H173 quedan resueltos de forma sólida y proporcionada, sin regresiones en aislamiento familiar ni en la migración Room 5→6; solo permanecen tres reservas menores de severidad Baja (**H180**, **H181** y **H182**), por lo que la revisión cierra como **`APROBADA_CON_RESERVAS`**.
