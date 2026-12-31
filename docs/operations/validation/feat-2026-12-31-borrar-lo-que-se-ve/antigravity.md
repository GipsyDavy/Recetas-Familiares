Commit: 2a19f8d69fd1e85875a80d8cf38728f3136523a2
Evidencia-SHA256: 436e66a9fdca3fd8addd862d2441adc403fa37156930f13604713e500b06880e
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

**Tarea:** `feat-2026-12-31-borrar-lo-que-se-ve` (sucesora de `feat-2026-12-31-borrados-y-formularios`) · Ronda 3 de 3.

---

## 1. Dictamen sobre H309, H310, H311 (incluidas las fotos) y el resto de correcciones de la ronda 2

- **H309 (Baja) — Cerrado.** `SharedComposables.kt:172` define `CHANGED_MEANWHILE = "Ha cambiado mientras tanto. Revísalo antes de borrar."` y lo emite únicamente cuando una confirmación de borrado abierta se cierra por un cambio remoto del elemento:
  - Despensa (`StockScreens.kt:223`), notas (`NotesScreens.kt:213`), listas de la compra (`RecetasApp.kt:875`), receta (`RecipeDetailScreen.kt:330`) y valoración (`RecipeDetailScreen.kt:303`, `RecipeScreens.kt:120-126`) lo anuncian por `viewModel.teller()` (aislado por cuenta y sesión, `RecetasViewModel.kt:719-722`) en el `SnackbarHost` principal.
  - Chat familiar y privado (`ChatSheet.kt:200, 211-221`) lo anuncian en su propio `snackbarHostState` con `scope.launch`, de modo que la llegada de otro mensaje no cancela el aviso (`ChatSheetScreenTest.kt:287-288`).
  - No se emite al cancelar, al cambiar de familia (`remember(activeFamilyId)`), al perder el permiso de edición en Compra (`remember(activeFamilyId, canEdit)`), ni cuando el elemento desaparece en despensa, notas, lista de la compra, valoración o chat. Queda solo un matiz menor en `RecipeDetail` cuando otra persona borra la receta mientras está abierta su confirmación (**H312**, Baja).
- **H310 (Baja) y R395 (Baja) — Cerrados.** `DetailsAndDialogsTest.kt:455-461` comprueba primero que `«Lentejas»` está visible en la ficha abierta, actualiza el flujo a `«Potaje»`, verifica que `«Lentejas»` desaparece y `«Potaje»` aparece antes de pulsar «Editar», y mantiene la comprobación del campo de edición.
- **H311 (Baja) y R394 (Baja) — Cerrados.**
  - **Título en modo cocina:** `RecipeBookScreen.kt:106, 142` resuelve `current(selectedRecipe!!)` antes de pasárselo a `CookingScreen` conservando el mismo `Preparation`, y lo cubre con `alCocinarElTituloEsElDeAhora` (`DetailsAndDialogsTest.kt:405-419`).
  - **Decisión sobre las fotos de la receta — Aceptable.** En `RecipeDetailScreen.kt:189, 200-203, 327-328`, `photos` se descarga por red mediante `loadPhotos(recipe.id)` al abrir la receta. Incluirlas en la clave de `OnlyIfUnchanged` provocaría cierres falsos y avisos engañosos de `«Ha cambiado mientras tanto»` cuando las fotos llegaran tras abrir la confirmación sin que nadie hubiera tocado la receta; y esperar a `loadPhotos` bloquearía el borrado sin conexión o con red lenta (a diferencia de `itemsFor` en Compra, que lee Room local). Mantener las fotos fuera de la comparación, fijarlo con prueba (`DetailsAndDialogsTest.kt:297-298`) y mutación (`H311 las fotos cierran la pregunta`) y declarar explícitamente en `HANDOFF.md:45` y `CONTINUAR.md:7613` el residuo (una foto subida justo entonces por otra persona se borra con la receta) es proporcionado y coherente con el dominio familiar.
- **R392 (Alta) — Cerrado.** `RecetasApp.kt:869-890` lee `viewModel.itemsFor(list.id)` (filtrado por familia activa en el repositorio), no muestra la confirmación hasta recibir la primera emisión (`null` no se trata como lista vacía), compara en orden `list.seen() to asked` frente a `current?.let { it.seen() to now }`, y `ShoppingListItemEntity.seen()` (`SharedComposables.kt:178`) omite `id`, fechas y `syncVersion` (evitando cierres al confirmarse altas offline) conservando `name`, `quantity`, `unit`, `note`, `checked`, `position`, `shoppingListId` y `deleted`. Cubierto en `DetailsAndDialogsTest.kt:334-381`, `FamilyChangeScreenTest.kt:250` y 9 mutaciones específicas.
- **R393 (Media) — Cerrado.** `NoteForm` (`NotesScreens.kt:286-308`) y `StockForm` (`StockScreens.kt:319-392`) usan `Sending` con `doing = SAVING` (`«Guardando…»`), deshabilitan todos los campos y botones mientras guardan y bloquean la salida con `LeaveFormOnBack(..., busy = sending.inProgress)`. En `RecetasViewModel.save` (`RecetasViewModel.kt:1187-1191`), si ya hay otro guardado en curso, ahora invoca `onProblem(NOT_SAVED)` en lugar de volver en silencio, evitando dejar el formulario bloqueado. Cubierto por `BackAndRotationTest.kt:252-285`, `RecetasViewModelTest.kt:851-854` y 21 mutaciones nuevas.
- **Verificación negativa en las pruebas de volver a preguntar:** `DetailsAndDialogsTest.kt:229, 253, 305, 376` comprueban `verify(exactly = 0)` con `any()` antes de volver a confirmar.

---

## 2. Claridad del aviso (`CHANGED_MEANWHILE`)

- **El aviso `«Ha cambiado mientras tanto. Revísalo antes de borrar.»` se entiende bien.** Es breve (ocho palabras, legible en un `Snackbar` incluso con fuente grande), sin jerga técnica, neutro en género para las seis superficies (receta, nota, producto, lista, valoración y mensaje), explica tanto la causa como la acción esperada, y al mostrarse en `SnackbarHost` también lo anuncia TalkBack.
- Resulta especialmente útil en **Compra** (R392), donde los productos de la lista no están a la vista desde `ShoppingListScreen`, así como en recetas largas, notas truncadas o productos de despensa con cambios en campos no visibles en la tarjeta.

---

## 3. Dictamen del rango completo (`e0291bd..2a19f8d`) y coherencia documental

- **Rango completo (diseño, seguridad y aislamiento familiar):** los 28 archivos del ámbito pertenecen exclusivamente a `android/app/src/{main,test}/.../ui/`, `android/app/build.gradle.kts` (`maxHeapSize = "1g"` solo en `testOptions.unitTests.all`), `CONTINUAR.md` y `docs/roadmap.md`. Sin cambios de servidor, contratos compartidos, migraciones Room, firma ni dependencias; fusionar en `main` no despliega ni publica versión.
  - **Aislamiento familiar y autorización:** las listas de `MainShell` siguen filtradas por `collectOf(activeFamilyId, ...)`; `itemsFor(list.id)` lee solo la familia activa; `confirmDelete`/`renaming`/`editing`/`showHabituales` de Compra se cierran al cambiar familia o perder `canEdit` (`R349`); `NoteForm`/`StockForm`/`RecipeForm` conservan `FormOwner`; `teller()` y `deleteRating` aíslan avisos y efectos por cuenta/sesión (`H305`); `inviteMember` e `InviteMemberDialog` mantienen la anti-enumeración (`H295`); `LocalUnfinished` está aislado por instancia de `RecetasApp` (`R378`).
  - **Protección frente a pérdida de datos y UX:** coherente en confirmaciones de borrado con actualización en vivo, búsqueda con `Modifier.covered()`, espera y error inline en formularios remotos y locales, protección al navegar con formularios a medias (`H288`), preservación de Compra al mirar Menú (`R329`), edición concurrente de mensajes (`R336`, `R373`, `R377`), chats tardíos desde Perfil (`R337`, `R376`) y pasos en cocina (`R371`).
- **Coherencia de `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md` con el código:**
  - `HANDOFF.md` (`fuentes/HANDOFF.md:1-57`): fiel al rango (`e0291bd..2a19f8d`), a los cambios de las tres rondas (incluidos R392–R395, H309–H311 y la decisión de las fotos), a las cifras de validación (`777` pruebas, `0` fallos, `197/197` errores a propósito, escaneo con salida `0`), a los residuos conocidos y a lo no probado. Único matiz menor: la frase de la línea 44 sobre H309 (*«ni si lo preguntado ya no está»*) tiene la excepción menor de `RecipeDetail` (**H312**).
  - `CONTINUAR.md` (`fuentes/CONTINUAR.md:7609-7621`): describe con exactitud lo implementado en `2a19f8d`, incluidos el aviso al cerrarse la pregunta, los productos de la lista de la compra, la exclusión de las fotos en recetas, el bloqueo breve al guardar despensa y notas, la anti-enumeración en invitaciones y los límites de lo probado.
  - `docs/roadmap.md` (`fuentes/roadmap.md:24`): recoge el sprint 3.2 con nivel **H** y un alcance coherente con el código del rango.

---

## 4. Hallazgos

### H312 — Baja · En `RecipeDetail`, si otra persona borra una receta con ingredientes o pasos mientras está abierta su confirmación, el diálogo se cierra con aviso de cambio
- **Origen:** **Introducido por este cambio** (`3166e5d8`, sobre la comparación introducida en `8ec528bf`).
- **Ubicaciones:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:326-338`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeBookScreen.kt:106, 165-179`; `HANDOFF.md:44`.
- **Escenario concreto:**
  1. Una persona abre una receta que tiene ingredientes o pasos y pulsa `Más opciones → Eliminar` (`confirmingDelete = true`), capturando `asked = Triple(recipe.seen(), ingredients.map { it.seen() }, steps.map { it.seen() })`.
  2. Mientras el diálogo permanece abierto, otra persona borra esa receta y la sincronización retira la receta y sus ingredientes/pasos de Room (comportamiento de retirada del contenido de recetas borradas del sprint 2.2, `roadmap.md:16`; no verificado directamente en `Daos.kt`/`Repositories.kt` por estar fuera de esta carpeta de lectura).
  3. Como `RecipeBookScreen.kt:106` hace `allRecipes.find { it.id == opened.id } ?: opened`, `RecipeDetail` no recibe señal de que la receta desapareció y siempre pasa un `Triple` no nulo a `OnlyIfUnchanged(asked, now, ...)`. Al vaciarse `ingredients` o `steps`, `now != asked` dispara `onChanged`, cerrando el diálogo y mostrando `«Ha cambiado mientras tanto. Revísalo antes de borrar.»`, a diferencia de despensa, notas, lista de la compra, valoración y chat, donde una desaparición no muestra ese aviso (como declara `HANDOFF.md:44`).
- **Propuesta mínima:** Pasar a `RecipeDetail` si la receta sigue presente en `allRecipes` (o pasar `now = if (stillThere) Triple(...) else null` a `OnlyIfUnchanged`) para igualar el comportamiento de las demás pantallas. **Aplazable.**

---

## 5. Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** **nada.** No hay hallazgos bloqueantes, altos ni medios abiertos.
- **Puede ir a una tarea posterior (y verificación manual antes de publicar):**
  - **H312** (Baja): distinguir desaparición de la receta frente a edición de sus ingredientes/pasos en `RecipeDetail`.
  - Residuos anteriores al rango declarados en `HANDOFF.md:47-48` y la decisión aceptada sobre fotos en `RecipeDetail` (`HANDOFF.md:45`).
  - Prueba manual en teléfono real, con **TalkBack** (incluido el anuncio de `CHANGED_MEANWHILE`, `Modifier.covered()` y `FormProblem`), en Android 15 o posterior y en compilación `release`.

---

## 6. Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w32/.superpowers/revision-69r3/`, sin modificar archivos, sin ejecutar comandos y sin lanzar subagentes):**
  - `encargo-antigravity.md`, `ronda2-codex.md`, `ronda2-antigravity.md`, `diff-correccion.patch` (`5d6c0a3..2a19f8d`), `diff-tarea.patch` (`e0291bd..2a19f8d`, cabecera y bloques revisados), `log.txt`, `evidencia.json` (`commit` `2a19f8d69fd1e85875a80d8cf38728f3136523a2`, `base_commit` `e0291bdd9b3b0b02593c86b65c30682bd1779d4b`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `duration_ms: 336697`), `tests.txt` (suma verificada manualmente línea a línea: `777` pruebas en `54` clases, `0` omitidas, `0` fallos o errores; +4 pruebas respecto a la ronda 2) y `scan.txt` (Semgrep `0` hallazgos en 5 packs locales; TruffleHog `0` verificados y `3` URI de ejemplo conocidas fuera del cambio; resultado `OK`).
  - Contraste estático de `mutaciones/errores.mjs` y `mutaciones/resultados.txt`: `197` líneas registradas como `cazado` (incluyendo los `42` casos nuevos de esta ronda para R392, R393, R394, H309, H311 y el desdoblamiento de `StockForm`), coherentes con los cambios de código y pruebas en `2a19f8d` y con la nota del encargo sobre las tandas de ejecución.
  - Lectura directa de las fuentes completas en `fuentes/`: `SharedComposables.kt`, `RecetasApp.kt`, `NotesScreens.kt`, `StockScreens.kt`, `RecipeBookScreen.kt`, `RecipeDetailScreen.kt`, `RecipeScreens.kt`, `ChatSheet.kt`, `ChatScreen.kt`, `PrivateChatScreen.kt`, `CookingScreen.kt`, `ProfileScreen.kt`, `GlobalSearchScreen.kt`, `MainSections.kt`, `ShoppingEditors.kt`, `RecipeFormScreen.kt`, `RecetasViewModel.kt`, `MainActivity.kt`, `build.gradle.kts`, `DetailsAndDialogsTest.kt`, `BackAndRotationTest.kt`, `ChatSheetScreenTest.kt`, `FamilyChangeScreenTest.kt`, `FamilyInViewTest.kt`, `NewItemFormsRenderTest.kt`, `CookingStepsTest.kt`, `RecetasViewModelTest.kt`, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`.
- **No ejecutado ni verificado directamente por este agente:**
  - No se ejecutaron Gradle, compilaciones, pruebas, el piloto oficial, el script de mutaciones ni los escáneres de seguridad (revisión en solo lectura sin comandos); los resultados proceden de las entradas aportadas en `C:/tmp/w32/.superpowers/revision-69r3/`.
  - No se leyeron `Daos.kt` ni `Repositories.kt` (fuera de la carpeta autorizada de esta ronda).
  - `owasp-compliance-checker` no está disponible en esta sesión; el análisis de seguridad y aislamiento familiar se basó en inspección estática, sin emitir un PASS automático de esa herramienta.
  - Sin probar en teléfono real, con TalkBack, en Android 15 o posterior ni en compilación `release`; la última revisión en emulador (Android 13) es del 24-12 y anterior a la unión con el 3.1 y a las correcciones de revisión.

**Revisiones pendientes:** ronda 3 de Codex para `feat-2026-12-31-borrar-lo-que-se-ve`. Con su veredicto favorable y el gate en verde, puede abrirse la PR e integrarse conforme a la autorización vigente.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
