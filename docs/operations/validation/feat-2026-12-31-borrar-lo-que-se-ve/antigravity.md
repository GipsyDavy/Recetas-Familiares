Commit: 5d6c0a34490ce3fc1ef76ee40f96913eb716e985
Evidencia-SHA256: c06e4247369abfd242452e826035e888170af1c3a13dd11058bd4ed04d12e455
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

**Tarea:** `feat-2026-12-31-borrar-lo-que-se-ve` (sucesora de `feat-2026-12-31-borrados-y-formularios`) · Ronda 2 de 3.

---

## 1. Dictamen sobre H306, H307, H308 y el resto de correcciones de la ronda 1

- **H306 (Baja) — Cerrado.** `Sending` (`SharedComposables.kt:184-204`) guarda el texto en curso (`doing`, por defecto `«Enviando…»`) y `RatingsSection` (`RecipeScreens.kt:130, 154, 161`) pasa `doing = "Eliminando…"` al borrar la valoración, mientras `FormProblem` (`SharedComposables.kt:219-231`) usa `doing` para mostrar y colorear el estado en curso. Al volver a pulsar «Guardar» tras fallar un borrado, `doing` vuelve a `«Enviando…»` (verificado en `DetailsAndDialogsTest.kt:1047-1049`). Mantener la repetición del fallo no resuelto al salir es coherente con la decisión aceptada en la ronda 1 (R386).
- **H307 (Baja) — Cerrado.** En `ProfileScreen.kt:314`, el icono «Editar nombre» pasa a `enabled = !editing`. Como `sendingName.send` solo se invoca con `editing == true` y `onDone = { editing = false }` corre tras `inProgress = false`, el lápiz queda deshabilitado tanto mientras está abierto el editor como durante el envío, y se reactiva al cancelar (`DetailsAndDialogsTest.kt:967-973`).
- **H308 (Baja) y R388 (Alta) — Cerrados.** En `RecipeScreens.kt:138`, «Añadir valoración» comprueba `enabled = !sending.inProgress`, impidiendo abrir un formulario nuevo mientras un borrado sigue en vuelo (así `form::close` no puede cerrar un borrador nuevo). Además, `FormProblem` sale fuera del bloque de `myRating != null` (`RecipeScreens.kt:154`), mostrando tanto `«Eliminando…»` como un posible error aunque la lista ya haya llegado sin la valoración (`DetailsAndDialogsTest.kt:1091-1110`).
- **R389 (Alta) — Cerrado en el nivel de pantalla.** `OnlyIfUnchanged` y `seen()` (`SharedComposables.kt:164-176`) retiran la confirmación si el contenido visible cambia en despensa (`StockScreens.kt:223-234`), notas (`NotesScreens.kt:213-224`) y listas de la compra (`RecetasApp.kt:869-883`), devolviendo la tarjeta deslizada a su sitio. En recetas (`RecipeDetailScreen.kt:195-196`), `confirmingDelete` usa como clave `recipe.seen()`, `ingredients.map { it.seen() }` y `steps.map { it.seen() }`; en chats (`ChatSheet.kt:211`), `deleting` se cierra también si cambia `body`. `seen()` omite metadatos de sincronización (`createdAt`, `updatedAt`, `syncVersion`, autoría de la receta e identificadores de ingredientes y pasos) para que la confirmación en el servidor no cierre una pregunta válida. Además, las fichas abiertas (`StockScreens.kt:107, 133-138`, `NotesScreens.kt:98, 126-131`, `RecipeBookScreen.kt:165-179`) enseñan y editan la versión actual, no la que había al abrirlas.
  - **Suficiencia de comparar en pantalla y no en la transacción local:** **suficiente** para el dominio familiar y proporcional al alcance de la tarea. La ventana residual entre la última recomposición y el toque (decenas de milisegundos) es órdenes de magnitud menor que la latencia de red o el borrado sin conexión, cuyo comportamiento fue aceptado explícitamente por el usuario el 2026-12-22 (H26) y está fijado en `ConcurrentEditSyncTest`. Llevar la comparación a la transacción de Room ampliaría el alcance a los repositorios sin poder cubrir cambios aún no descargados.
  - **Mantener la pregunta si el elemento desaparece (`now == null`):** decisión razonable en despensa, notas, receta y lista de la compra, porque evita que el botón «Eliminar» de una ficha ya borrada por otra persona parezca no responder y permite cerrarla sin daño al confirmar (`DetailsAndDialogsTest.kt:357-368`).
- **R390 (Media) — Cerrado.** `rememberSending` (`SharedComposables.kt:209-215`) enlaza `InviteMemberDialog` (`ProfileScreen.kt:1271-1272`) y `EditMemberDialog` (`ProfileScreen.kt:942-943`) con `tell` (`viewModel.teller()`, que filtra por cuenta/sesión) para anunciar en el `Snackbar` cualquier fallo si la familia cambia sola y desmonta el diálogo; «Cancelar» llama a `sending.forget()` para no repetir un fallo ya visto (`DetailsAndDialogsTest.kt:922-963`). Como `showInvite` y `memberToEdit` se recuerdan con `activeFamilyId` como clave (`ProfileScreen.kt:107, 116`), una respuesta exitosa tardía de una familia anterior solo muta el `MutableState` huérfano de la familia anterior y no cierra un diálogo nuevo abierto en la siguiente. `CreateFamilyDialog` y `VerifyEmailCodeDialog` no dependen de `activeFamilyId` ni pueden cerrarse mientras envían, y `busy()` (`ProfileScreen.kt:122-125`) impide que un chat tardío los tape.
- **R391 (Baja) — Cerrado.** `DetailsAndDialogsTest.kt:1070-1088` usa `neverEqualPolicy()`, cuenta recomposiciones con `SideEffect` (`assertEquals(before + 1, drawn)`) y ejercita por separado el cambio de identificador, el cambio exclusivo de `syncVersion` y el cambio exclusivo de `stars`.

---

## 2. Qué entiende la persona cuando la pregunta de borrar se cierra sola y si hace falta decirle algo

- **Cuando el cambio está a la vista:** si la persona tenía abierta una nota, un producto o la cabecera de una receta y otra persona cambia el título o el texto visible (o edita un mensaje en el chat, o renombra una lista de la compra), al desaparecer el diálogo ve de inmediato el texto nuevo detrás (o la tarjeta deslizada vuelve a su sitio ya actualizada). Aun así, el cierre súbito sin aviso puede causar un instante de extrañeza (*«¿lo he cancelado sin querer?»*).
- **Cuando el cambio NO está a la vista:** en una receta larga (si cambia un ingrediente o un paso por debajo del pliegue), al deslizar un producto de la despensa (si cambian `note` o `lowStockThreshold`, que `StockItemCard` no pinta), al deslizar una nota larga (si cambia a partir de la tercera línea, cortada en `NoteCard`), en una lista de la compra completada (si cambia `note`, oculta tras `«Completada»` en `RecetasApp.kt:837`), o con **TalkBack** (donde el diálogo desaparece sin anuncio hablado), la pantalla queda visualmente idéntica. La persona puede creer que el diálogo falló y volver a pulsar «Eliminar» y confirmar sin saber que algo cambió.
- **Dictamen:** **sí conviene mostrar un aviso breve** (p. ej. un `Snackbar` tipo *«Ha cambiado mientras tanto. Revísalo antes de borrar.»*) cuando el diálogo se retira solo por un cambio remoto. No obstante, como la protección ante borrado accidental funciona, la concurrencia en los segundos en que está abierta una confirmación es poco frecuente y no hay pérdida de datos ni regresión funcional, se registra como reserva aplazable (**H309**, Baja).

---

## 3. Dictamen del rango completo (`e0291bd..5d6c0a3`) y coherencia documental

- **Rango completo (seguridad, aislamiento familiar y diseño):** solo toca Android (`ui/`, `build.gradle.kts` limitado a `maxHeapSize = "1g"` en `unitTests`, y pruebas unitarias) y documentación; sin cambios de servidor, migraciones, contratos, dependencias ni firma. No se observan fugas entre familias ni regresiones de autorización: los flujos de búsqueda y listas siguen filtrados por `activeFamilyId` (`collectOf`); `ShoppingListScreen` y `ShoppingListDetail` cierran sus diálogos/hojas al perder `canEdit` (`R349`); `FormOwner` protege las altas; `inviteMember` conserva la anti-enumeración en éxito, error y texto de ayuda (`H295`); `LocalUnfinished` se aísla por instancia de `RecetasApp` (`R378`); `teller()` y `deleteRating` bloquean avisos o efectos cruzados entre cuentas/sesiones (`H305`). En pérdida de datos y UX, el conjunto cubre coherentemente confirmaciones de borrado, búsqueda con `Modifier.covered()`, formularios con espera y error inline, `LeaveFormOnBack`, preservación de Compra al mirar el Menú (`R329`), edición de mensajes (`R336`, `R373`, `R377`), chat tardío desde Perfil (`R337`, `R376`) y pasos en cocina (`R371`).
  - *Nota de frontera en listas de la compra:* `ShoppingListEntity.seen()` cubre los metadatos de la lista (`name`, `note`, `completed`), pero no los productos añadidos dentro de ella (que tampoco se ven desde `ShoppingListScreen`, donde el diálogo ya avisa *«Se borra la lista con todos sus productos»*). Es un límite coherente con el alcance de esa pantalla.
- **Coherencia de `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md` con el código:**
  - `HANDOFF.md` (`fuentes/HANDOFF.md:1-51`): coincide con el rango (`e0291bd..5d6c0a3`), la sucesión de `feat-2026-12-31-borrados-y-formularios`, los cambios de esta ronda (R388–R391, H306–H308), la nota sobre la comparación en pantalla y `H26`, las cifras de pruebas (`773` pruebas, `0` fallos), el escaneo con salida `0`, los residuos (incluidas las raciones en `Preparation`) y lo no probado (ahora menciona también Android 15 o posterior).
  - `CONTINUAR.md` (`fuentes/CONTINUAR.md:7609-7621`): describe con fidelidad el comportamiento implementado en `5d6c0a3`, incluida la retirada de la confirmación si cambia lo que se iba a borrar, la vista/edición actualizada, `«Eliminando…»`, la anti-enumeración al invitar y lo no probado.
  - `docs/roadmap.md` (`fuentes/roadmap.md:24`): refleja el sprint 3.2 con nivel **H** y un alcance coherente con el código.
  - *Matiz menor:* en `RecipeBookScreen.kt:139`, `CookingScreen` sigue recibiendo `selectedRecipe!!` en vez de `current` (ver **H311**), y en `RecipeDetailScreen.kt:196` las fotos no participan en la clave de `confirmingDelete`; son detalles menores que no desvirtúan el resumen documental.

---

## 4. Hallazgos

### H309 — Baja · Al cerrarse sola la confirmación de borrado por un cambio remoto no se avisa a la persona
- **Origen:** **Introducido por este cambio** (`8ec528bf`, y `1ceadbde` en valoraciones).
- **Ubicaciones:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/SharedComposables.kt:164-168`; `NotesScreens.kt:213-224`; `StockScreens.kt:223-234`; `RecetasApp.kt:869-883`; `RecipeDetailScreen.kt:195-196`; `RecipeScreens.kt:119`; `ChatSheet.kt:208-212`.
- **Escenario concreto:**
  1. La persona abre la confirmación de borrar una receta larga desde arriba, o desliza en el listado un producto de despensa, una nota larga o una lista de la compra completada.
  2. Mientras el diálogo está abierto, otra persona modifica un campo que no está a la vista (un paso o ingrediente por debajo del pliegue, la nota o el umbral del producto en `StockItemCard`, el cuerpo cortado en `NoteCard`, o `note` en una lista marcada como `«Completada»` en `RecetasApp.kt:837`).
  3. Al llegar el cambio, el diálogo se cierra en silencio (y la tarjeta vuelve a su sitio) sin ningún mensaje visual ni hablado para TalkBack. Como lo visible no ha cambiado, la persona puede pensar que la pantalla falló y volver a confirmar el borrado sin revisar qué cambió.
- **Propuesta mínima:** Emitir un aviso breve en el `Snackbar` (p. ej. `«Ha cambiado mientras tanto. Revísalo antes de borrar.»`) únicamente cuando una confirmación abierta se cierra por cambio remoto del elemento (no al cancelar ni al cambiar de familia). **Aplazable.**

### H310 — Baja · En `loAbiertoSeVeYSeEditaComoEstaAhora`, la aserción de la receta busca un título que nunca estuvo abierto
- **Origen:** **Introducido por este cambio** (`8ec528bf`).
- **Ubicación:** `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/DetailsAndDialogsTest.kt:80-81, 333, 348-353`.
- **Escenario concreto:**
  1. La prueba abre la receta `lentils` (`id = "r1"`, título `«Lentejas»`) y actualiza el flujo a `lentils.copy(title = "Potaje")`.
  2. En la línea `350` comprueba `compose.onNodeWithText("Lentejas de la abuela").assertDoesNotExist()`, que es el título de `stew` (`"r2"`), ausente en toda la prueba.
  3. Aunque la línea `353` sí comprueba `«Potaje»` al entrar en «Editar» y el código de producción pasa `recipe = current` a `RecipeDetail` (`RecipeBookScreen.kt:165-167`), la prueba no verifica que `«Lentejas»` desaparezca del detalle antes de pulsar «Editar».
- **Propuesta mínima:** Cambiar `"Lentejas de la abuela"` por `"Lentejas"` en `DetailsAndDialogsTest.kt:350` y comprobar que `«Potaje»` ya aparece antes de abrir «Editar». **Aplazable.**

### H311 — Baja · En recetas abiertas, `confirmingDelete` no incluye cambios en fotos y el modo cocina conserva el título con el que se abrió la receta
- **Origen:** **Mixto:** la ausencia de `photos` en la clave de `confirmingDelete` es **introducida por este cambio** (`8ec528bf`); pasar `selectedRecipe!!` a `CookingScreen` es **anterior al cambio** (`RecipeBookScreen.kt:139`) y ahora contrasta con `current` en `RecipeDetail`.
- **Ubicaciones:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:189, 195-196`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeBookScreen.kt:139-142, 165`.
- **Escenario concreto:**
  1. La persona abre una receta (sin fotos cacheadas aún o antes de que llegue una foto subida por otra persona) y abre `«¿Eliminar receta?»`. Llegan fotos nuevas a `photosFor(recipe.id)` (que también se borran con la receta), pero `confirmingDelete` permanece abierto porque su clave solo observa `recipe`, `ingredients` y `steps`.
  2. Por otro lado, si otra persona cambia el título de una receta mientras está abierta, `RecipeDetail` muestra el título nuevo (`current`), pero al entrar en «Cocinar» la cabecera de `CookingScreen` vuelve a mostrar el título anterior (`selectedRecipe!!`), aunque pasos e ingredientes sí se leen en directo.
- **Propuesta mínima:** Incluir una proyección estable de `photos` (p. ej. `photos.map { it.id to it.caption }`) en la clave de `confirmingDelete` en `RecipeDetailScreen.kt:196`, y calcular `current` antes del `when` en `RecipeBookScreen.kt` para pasárselo también a `CookingScreen`. **Aplazable.**

---

## 5. Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** **nada.** No hay hallazgos bloqueantes, altos ni medios abiertos.
- **Puede ir a una tarea posterior (y verificación manual antes de publicar):**
  - **H309**, **H310** y **H311** (los tres de severidad Baja).
  - Prueba manual en dispositivo real, con **TalkBack** (incluyendo `Modifier.covered()` en búsqueda, `FormProblem` y el cierre de confirmaciones), en Android 15 o posterior y en compilación `release`.

---

## 6. Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w32/.superpowers/revision-69r2/`, sin modificar archivos, sin ejecutar comandos y sin lanzar subagentes):**
  - `encargo-antigravity.md`, `ronda1-codex.md`, `ronda1-antigravity.md`, `diff-correccion.patch` (`726d925..5d6c0a3`), `diff-tarea.patch` (`e0291bd..5d6c0a3`), `log.txt`, `evidencia.json` (`commit` `5d6c0a34490ce3fc1ef76ee40f96913eb716e985`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `duration_ms: 352631`), `tests.txt` (suma verificada manualmente línea a línea: `773` pruebas en `54` clases, `0` omitidas, `0` fallos o errores) y `scan.txt` (Semgrep `0` hallazgos en 5 packs locales; TruffleHog `0` verificados y `3` URI de ejemplo conocidas fuera del cambio; resultado `OK`).
  - Lectura directa de todos los archivos de `fuentes/`: `SharedComposables.kt`, `RecipeScreens.kt`, `RecipeDetailScreen.kt`, `RecipeBookScreen.kt`, `NotesScreens.kt`, `StockScreens.kt`, `ProfileScreen.kt`, `RecetasApp.kt`, `ChatSheet.kt`, `ChatScreen.kt`, `PrivateChatScreen.kt`, `GlobalSearchScreen.kt`, `MainSections.kt`, `ShoppingEditors.kt`, `RecipeFormScreen.kt`, `CookingScreen.kt`, `RecetasViewModel.kt`, `MainActivity.kt`, `build.gradle.kts`, `DetailsAndDialogsTest.kt`, `FamilyChangeScreenTest.kt`, `ChatSheetScreenTest.kt`, `BackAndRotationTest.kt`, `CookingStepsTest.kt`, `FamilyInViewTest.kt`, `NewItemFormsRenderTest.kt`, `RecetasViewModelTest.kt`, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`.
- **No ejecutado ni verificado directamente por este agente:**
  - No se ejecutaron Gradle, compilaciones, pruebas, el piloto oficial ni los escáneres (revisión de solo lectura sin comandos); los resultados verificados proceden de las entradas aportadas en `C:/tmp/w32/.superpowers/revision-69r2/`.
  - El paquete de la ronda 2 no incluye la carpeta `mutaciones/`; el resultado `155/155` de errores a propósito consta como declarado por el implementador en `encargo-antigravity.md` y `HANDOFF.md`, no contrastado directamente en esta ronda.
  - `owasp-compliance-checker` no está disponible en esta sesión; el análisis de seguridad y aislamiento familiar se hizo por inspección estática del diff y las fuentes, sin declarar conformidad automática de dicha herramienta.
  - Sin probar en móvil real, con TalkBack, en Android 15 o posterior ni en compilación `release`; el recorrido en emulador (Android 13) es del 24-12 y anterior a la unión con el 3.1, H288, R329, R336, R337, R349 y las correcciones de revisión.

**Revisiones pendientes:** ronda 2 de Codex para `feat-2026-12-31-borrar-lo-que-se-ve`. Con su veredicto favorable y el gate en verde, puede abrirse la PR e integrarse conforme a la autorización vigente.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
