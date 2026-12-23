Commit: c0de4b09d2ab3da0bf50731d40ccad38498f584d
Evidencia-SHA256: f6c0e9a00a834f05ac6dab56056baa59b65ad243009776383921e41da9ba4531
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión independiente de diseño y riesgo (ronda 1 de 3) de `fix-2026-12-23-familia-formulario` (`9da301aa..c0de4b09`, sprint 2.2b, solo Android, sin cambios de servidor, contrato ni esquema Room). Revisión en solo lectura sobre `.superpowers/revision-32/`, sin modificar archivos, ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** El cambio resuelve de forma limpia y proporcionada **R113** (aislamiento de familia y sesión al guardar nuevas notas, artículos de despensa y listas de la compra), **R121** (aceptación de coma y bloqueo con explicación en `StockForm`, incluidas las correcciones de **R150**) y las pruebas pedidas en el 2.2 (**R140** con **R151**, **R141** y **H140**), sin regresiones en recetas. Se registran cuatro reservas no bloqueantes (**H150** y **H151** de severidad **Media**; **H152** y **H153** de severidad **Baja**).

---

## Hallazgos (desde H150)

| ID | Severidad | Origen | Impide aprobar |
|---|---|---|---|
| H150 | Media | Introducido en 2.2b (sobre canal de avisos anterior) | No (aplazable) |
| H151 | Media | Código anterior; omisión introducida en `HANDOFF.md` en 2.2b | No (aplazable) |
| H152 | Baja | Introducido en 2.2b (sobre límite anterior de `StockForm`) | No (aplazable) |
| H153 | Baja | Documentación de coordinación (`HANDOFF.md` vs `docs/roadmap.md`) | No (commit de cierre) |

### H150 — Media — En despensa y notas, `OTHER_FAMILY` solo sale 4 segundos en un `Snackbar` y queda en cola si hay aviso de actualización

**No impide aprobar. Aplazable (sprint 3.2).**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:138-139, 710, 1659`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1048-1051`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:467-470, 483-489`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/NotesScreens.kt:99-105`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/StockScreens.kt:117-123`
- **Origen:** Introducido en 2.2b al enviar el nuevo error `OTHER_FAMILY` por `_userMessage` (mismo canal que ya usaban `INVALID_STOCK`, `INVALID_NOTE` y `DELETED_MEANWHILE`), a diferencia de `RecipeFormScreen.kt:287-290, 320`, donde `OTHER_FAMILY_RECIPE` se muestra fijo encima de los botones.
- **Escenario concreto:**
  1. Una persona abre el formulario de nota o de despensa y escribe un texto largo (p. ej., una nota de varios párrafos); mientras escribe, `refreshFamiliesFromServer()` cambia la familia activa porque la han quitado de la anterior.
  2. Pulsa «Guardar». El repositorio bloquea correctamente el guardado y el formulario permanece abierto con lo escrito, pero `OTHER_FAMILY` (*«Ya no estás en la familia en la que empezaste a escribir, así que no se ha guardado. Cancela y vuelve a crearlo en la familia actual.»*, 134 caracteres / 25 palabras) se muestra únicamente en el `SnackbarHost` global con la duración por defecto (`SnackbarDuration.Short`, ~4 s), lejos de los botones donde está mirando.
  3. En 4 segundos una persona que lea despacio o use lector de pantalla apenas llega a leer la instrucción y decidir si copiar su texto antes de pulsar «Cancelar» (que descarta los campos sin confirmación). Además, si en ese momento está abierto el `Snackbar` de actualización con `SnackbarDuration.Indefinite` (`RecetasApp.kt:483-489`, comportamiento anterior), el aviso queda en cola y al pulsar «Guardar» no aparece nada en pantalla hasta descartar el de actualización.
  4. Detalle menor de redacción en el mismo texto: *«vuelve a crearlo»* usa masculino también cuando la persona está creando una nota (*«Nueva nota»*; `OTHER_FAMILY_RECIPE` sí concuerda con *«vuelve a crearla»*).
- **Propuesta mínima:** Pasar un callback `onError` a `StockForm` y `NoteForm` (como en `RecipeFormScreen.kt:320`) para mostrar el error de guardado de forma persistente encima de los botones con `liveRegion = LiveRegionMode.Polite` —aprovechando la zona de error que ya tiene `StockForm`—, o como mínimo emitir estos rechazos con `SnackbarDuration.Long` y acción de cierre; y usar fórmula concordada o neutra (*«Cancela y vuelve a escribir en la familia actual.»*).

### H151 — Media — La búsqueda de otras vías de cruce entre familias en `HANDOFF.md` omite las acciones de `FamilyMemberRepository`

**No impide aprobar. Aplazable (junto a C1 / sprint 6.2).**

- **Ubicación:**
  - `HANDOFF.md:21-24`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:431-435, 466-495, 501-510`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:447-458, 481-492, 502-537, 576-585, 1294-1302`
- **Origen:** Código **anterior** a 2.2b; la afirmación en `HANDOFF.md:21-24` de que solo queda el chat familiar (**C1**) se añade en esta tarea.
- **Escenario concreto:**
  1. `HANDOFF.md:21-24` concluye que, aparte de despensa, notas y recetas, solo queda el chat familiar (**C1**) como vía en la que algo hecho para una familia puede aplicarse a otra.
  2. Sin embargo, las operaciones de `FamilyMemberRepository` también leen `sessionStore.familyId` al enviar, sin vincularlo a la familia visible al abrir el diálogo o el selector:
     - **`inviteMember` (`Repositories.kt:431-435`):** si quien administra dos familias A y B abre el diálogo para invitar a alguien a A y mientras escribe el correo `refreshFamiliesFromServer()` cambia la familia activa a B (por expulsión de A), al enviar invita a esa persona —incluso con rol `ADMIN`— a la **familia B**, dándole acceso a los datos de otra familia.
     - **`uploadFamilyAvatar` (`Repositories.kt:501-510`):** al salir a la galería del sistema para elegir la foto del grupo A, si la familia activa cambia a B entretanto, la foto se sube como imagen de la **familia B**.
     - **`updateMemberRole`, `updateMember`, `removeMember` (`Repositories.kt:466-495`):** si el `userId` pertenece a ambas familias (caso habitual en grupos familiares), el cambio de rol, edición o expulsión se aplica sobre B en lugar de A. (Lo mismo ocurre en menor medida con `createOrGetConversation(otherUserId)` en `RecetasViewModel.kt:1294-1302`.)
- **Propuesta mínima:** Corregir el resumen en `HANDOFF.md` y anotar estas operaciones junto a C1 (en 6.1 o 6.2) para que reciban la `familyId` capturada al abrir el diálogo/selector (o comprueben `FormOwner`) en vez de leer `sessionStore.familyId` al enviar.

### H152 — Baja — Accesibilidad y visibilidad en `StockForm`: dos `liveRegion` simultáneas y mayor riesgo de recorte sin desplazamiento

**No impide aprobar. Aplazable (sprint 3.2).**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/StockScreens.kt:398-443`
  - `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/NewItemFormsRenderTest.kt:108-109`
- **Origen:** Introducido en 2.2b en `StockScreens.kt:423-439` sobre dos limitaciones anteriores declaradas (el `Column` sin desplazamiento y `nameError` sin texto accesible).
- **Escenario concreto:**
  1. **Dos `liveRegion` simultáneas:** si la persona introduce valores inválidos a la vez en *Cantidad* (`-1`) y en *Umbral de stock bajo* (`poco`) y pulsa «Guardar», el bucle de `StockScreens.kt:423-432` añade en el mismo frame dos `Text` hermanos, cada uno con `Modifier.semantics { liveRegion = LiveRegionMode.Polite }`. En Android/TalkBack, dos regiones vivas simultáneas pueden interrumpirse entre sí y anunciar solo la segunda. (Además, si falla *Nombre \** en la línea 435, `nameError` solo cambia el borde a rojo sin mensaje ni `liveRegion`, anterior a 2.2b.)
  2. **Recorte vertical al desplegar «avanzado» con avisos:** aunque el falta de desplazamiento de `StockForm` y `NoteForm` es anterior y está anotada en `HANDOFF.md:25`, abrir automáticamente la sección avanzada (`if (thresholdError) showAdvanced = true`) y añadir uno o dos mensajes multilínea encima de los botones empuja estos últimos ~180–250 dp hacia abajo dentro del `Scaffold` real (con barra superior y barra inferior de pestañas). Con notas de varias líneas o escala de fuente de accesibilidad aumentada, los avisos y botones pueden quedar recortados incluso en móviles de tamaño corriente. `NewItemFormsRenderTest.kt:108-109` prueba `StockForm` aislado y usa `assertExists()` en vez de `assertIsDisplayed()`, por lo que no detecta si el aviso queda fuera de pantalla.
- **Propuesta mínima:** Renderizar los avisos activos de `StockForm` dentro de un único nodo con `liveRegion = LiveRegionMode.Polite` (un único `Text` con los avisos unidos por salto de línea o un contenedor único); añadir desplazamiento vertical (`verticalScroll(rememberScrollState())`) y texto accesible para `nameError` en el sprint 3.2; y usar `assertIsDisplayed()` en `NewItemFormsRenderTest.kt:108-109`.

### H153 — Baja — Desalineación entre `HANDOFF.md` y `docs/roadmap.md` sobre lo diferido a 3.1, 3.2 y 6.1

**No impide aprobar. Corregible en el commit de cierre (fuera de `owned_paths`).**

- **Ubicación:**
  - `HANDOFF.md:24-25`
  - `docs/roadmap.md:24-25, 28, 61-63`
- **Origen:** Documentación de coordinación de 2.2b (`docs/roadmap.md` no está en `owned_paths` de la tarea).
- **Escenario concreto:**
  1. `HANDOFF.md:24` asigna **C1** (chat familiar) al **sprint 6.1**, pero `docs/roadmap.md:28` solo lista *«Reconexión en bucle del chat tras el cierre 1008»* y no menciona C1.
  2. `HANDOFF.md:25` asigna el desplazamiento de los formularios de despensa y notas al **sprint 3.2**, pero `docs/roadmap.md:25` solo lista confirmaciones de borrado, apertura de resultados de búsqueda y no cerrar formularios antes de guardar.
  3. El encargo sitúa en el **sprint 3.1** conservar el formulario abierto al girar el móvil, mientras `docs/roadmap.md:24` solo recoge *«conservar paso y temporizador al girar»*.
  4. Cuando `HANDOFF.md` se sustituya en la tarea siguiente, estos tres compromisos quedarían sin rastro en la hoja de ruta.
- **Propuesta mínima:** Al cerrar 2.2b, añadir en `docs/roadmap.md` el desplazamiento de formularios (y H150/H152) en 3.2, formularios al girar en 3.1, y C1 (junto con H151) en 6.1 o 6.2.

---

## Valoración por criterios de diseño y riesgo

- **Aislamiento entre familias en el código modificado (R113):**
  - `FormOwner(familyId, userId, cacheGeneration)` (`RecipeInput.kt:27`) y `SessionStore.formOwner()` (`Repositories.kt:130-133`) leen `cacheGeneration` antes que `familyId` y `userId`, manteniendo el comportamiento de fallo cerrado que ya tenían las recetas.
  - `NotesScreen` (`NotesScreens.kt:98`) y `StockList` (`StockScreens.kt:116`) capturan `owner` con `remember { viewModel.formOwner() }` al entrar en el formulario de alta, y `StockRepository.create` (`Repositories.kt:705-716`) y `FamilyNoteRepository.create` (`Repositories.kt:1655-1665`) comprueban `sessionStore.formOwner() != owner` dentro de la misma transacción de Room que escribe `owner.familyId`. Si `owner` era `null` al abrir el formulario, rechazan guardar con `NOT_SAVED`.
  - `ShoppingListRepository.createList` (`Repositories.kt:1482-1492`) —acción de un toque sin texto del usuario— comprueba que `formOwner()` no cambie antes de escribir en transacción y devuelve `null` (avisando con `NOT_SAVED_SHOPPING` sin abrir lista en `RecetasViewModel.kt:858-867`).
  - Ediciones y borrados en recetas, despensa, notas y listas de la compra comprueban la familia de la fila dentro de la transacción (`liveItem`, `liveNote`, `liveList`, `findByIdForFamily`); en `ShoppingListDetail` (`RecetasApp.kt:721`), cambiar de familia cierra inmediatamente el detalle de la lista anterior y `addItem` exige `liveList(listId, familyId)`.
  - Recetas (`RecipeFormScreen.kt:85`, `RecipeRepository.create`, `RecetasViewModel.kt:974-978`): el renombrado no introduce regresiones.
  - Sobre otras vías anteriores: productos, ingredientes, pasos, favoritos, fotos de receta, menús, valoraciones y mensajes privados quedan acotados a una entidad o conversación de su familia; además de **C1** (chat familiar), quedan abiertas las operaciones de `FamilyMemberRepository` señaladas en **H151**.
- **Cantidades y umbrales en despensa (R121 y R150):**
  - `StockForm` (`StockScreens.kt:374-375, 403-404, 418-443`) sustituye `toDoubleOrNull()` por `parseQuantity()` (`RecetasViewModel.kt:113-114`): admite coma y punto, acepta `0`, convierte campos vacíos en `null` sin error, y bloquea textos no numéricos, negativos, `NaN` o infinitos sin borrar el valor previo.
  - Los dos mensajes (`INVALID_STOCK_QUANTITY` e `INVALID_STOCK_THRESHOLD` en `RecetasViewModel.kt:99-100`) son claros, en español cotidiano, distinguen el campo afectado, incluyen un ejemplo con coma (`1,5`) y están situados justo encima de los botones; si el umbral estaba oculto, se despliega automáticamente (`showAdvanced = true`).
  - La validación de límites máximos del servidor (`MAX_SHOPPING_QUANTITY`) se conserva en `StockRepository.isValid`.
- **Pruebas de favoritos (R140, R151, R141, H140):**
  - Sin cambios en el código de producción de favoritos.
  - R140 + R151 (`ConcurrentEditSyncTest.kt:1433-1450`): comprueba explícitamente el fallo por `IOException`, la `resultVersion == 5L` registrada para la marca pendiente y la retirada remota en versión 5, detectando la mutación `>=` por `>` en `Repositories.kt:955`.
  - R141 (`FavoriteSyncSequencesTest.kt:236-261`): recorre también el final ambiguo y exige convergencia entre servidor y móvil con cero pendientes.
  - H140 (`FavoriteSyncSequencesTest.kt:268-274`): restringe `looksLikeOurLostMark()` a los identificadores de marcas retiradas pendientes con `syncVersion == 0L`, alineado con `unmarkedAfterwards`.
- **Proporcionalidad:**
  - Cambio acotado a 6 archivos de producción y 10 de pruebas en Android, reutilizando `FormOwner`, `parseQuantity` y `RoomTransactor` ya existentes sin tocar servidor, contratos ni esquema de Room. Proporcionado para una app familiar.
- **Coherencia documental (`HANDOFF.md` y `docs/roadmap.md`):**
  - `HANDOFF.md` describe con fidelidad el código de 2.2b, las 413 pruebas, las limitaciones no probadas y las autorizaciones vigentes, salvo las omisiones señaladas en **H151** y las desalineaciones con `docs/roadmap.md` recogidas en **H153**. `docs/roadmap.md:25` ya corrige el texto anterior de H91 (despensa y notas no cierran antes de guardar).

---

## Qué impide aprobar y qué pasa a tareas posteriores

- **Impide aprobar:** Nada.
- **Commit de cierre (fuera de `owned_paths`):** actualizar `docs/roadmap.md` (**H153**) y completar el resumen de vías pendientes en `HANDOFF.md` (**H151**).
- **Tareas posteriores:** **H150** (errores persistentes dentro de `StockForm`/`NoteForm`) y **H152** (única `liveRegion` y desplazamiento de `StockForm`/`NoteForm`) en el sprint 3.2; **H151** (`FamilyMemberRepository` con familia capturada) junto a **C1** en 6.1 o 6.2; y los residuos anteriores ya registrados (**R142**, **H141**, **R112**, **R92**, **H31/H33/H35**, **R31/R33**, **R55/R66**, e iOS por decisión del usuario).

---

## Validación

- **Ejecutada (inspección en solo lectura sobre `.superpowers/revision-32/`, sin ejecutar comandos):**
  - Lectura íntegra de `encargo-antigravity.md`, `diff-tarea.patch` (941 líneas, 16 archivos), `diff-correccion.patch` (100 líneas, correcciones de R150 y R151), `ronda1-codex.md`, `anterior-codex.md`, `anterior-antigravity.md`, `log.txt`, `evidencia.json` (`commit: c0de4b09d2ab3da0bf50731d40ccad38498f584d`, `base_commit: 9da301aa54a8061dc8b33db3dd804f47ef8b984c`, correspondencia exacta de las 16 rutas en `owned_paths`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `230478 ms`), `tests.txt` (suma independiente comprobada sobre las 38 clases: **413 pruebas**, 0 omitidas, 0 fallos, 0 errores) y `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes).
  - Lectura de las fuentes completas relevantes en `fuentes/`: `RecipeInput.kt`, `Repositories.kt`, `NotesScreens.kt`, `StockScreens.kt`, `RecipeFormScreen.kt`, `ShoppingEditors.kt`, `RecetasViewModel.kt`, `RecetasApp.kt`, `SessionStore.kt`, `AppContainer.kt`, `Daos.kt`, `FormOwnerTest.kt`, `NewItemFormsRenderTest.kt`, `FavoriteSyncSequencesTest.kt`, `RecipeFormRenderTest.kt`, `RecetasViewModelTest.kt`, `FavoriteAndNoteRepositoryOfflineTest.kt`, `StockRepositoryOfflineTest.kt`, `ShoppingListRepositoryOfflineTest.kt`, los tramos pertinentes de `ConcurrentEditSyncTest.kt` y `RecipeSaveTest.kt`, `HANDOFF.md` y `roadmap.md`.
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación de APK, las 22 mutaciones declaradas por el implementador, Semgrep, TruffleHog, `owasp-compliance-checker` ni el cálculo local del SHA-256 de `evidencia.json` (se toma el del encargo), por la restricción de solo lectura. No se emite un PASS automatizado de OWASP.
  - Tampoco se han inspeccionado pantallas fuera de `fuentes/` (p. ej., `ProfileScreen` o `MembersScreen`).
  - Según declara `HANDOFF.md:27, 46` y el encargo: no probado en emulador, móvil real, compilación release ni actualización sobre la 1.5.0 instalada. iOS queda fuera de ámbito por decisión del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

R113, R121 (con R150) y las pruebas de R140 (con R151), R141 y H140 quedan bien resueltos y proporcionados, sin hallazgos bloqueantes ni regresiones; constan cuatro reservas no bloqueantes (**H150**, **H151**, **H152**, **H153**), por lo que la ronda 1 de Antigravity cierra como **`APROBADA_CON_RESERVAS`**. Queda pendiente la ronda 2 de Codex.
