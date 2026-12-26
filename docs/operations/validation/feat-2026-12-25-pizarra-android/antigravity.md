Commit: de79490052c1fb1b0ca3d9a58b5fc6e6b8c2b261
Evidencia-SHA256: 0436a75c8ceca92d7565f2c737289e23aad73c9417aed099734365469f98ac34
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

---

## Resumen de dictamen

La migración a los cinco apartados y a la Pizarra de Obrador en Android está bien estructurada, es fiel en lo esencial a `DESIGN.md` y resuelve con rigor el aislamiento de los chats, las notificaciones privadas entre familias (`unreadOfAll`/`ownConversations`/`foreignConversations`/`unresolvedConversations`), la protección de snapshots de novedades (`activityClock`) y el cierre de pantallas y diálogos al cambiar de familia. No se ha encontrado ningún camino que filtre datos entre cuentas ni entre familias de terceros.

No obstante, el veredicto es **CAMBIOS_REQUERIDOS** por una **regresión funcional directa (H262, Alta)** —se pierde la posibilidad de borrar la foto de una receta cuando solo tiene una— y por cuatro defectos de severidad **Media** introducidos en este cambio (permisos/carrera en «+ Lista», duplicación de lecturas en TalkBack más botón anidado en checkbox, objetivo táctil de 28 dp en el menú y recortes con letra grande, y contradicciones en `docs/roadmap.md`, `DESIGN.md`, `CONTINUAR.md` y `HANDOFF.md`).

### Qué impide aprobar vs. qué puede ir a una tarea posterior

- **Impide aprobar (ronda 2):**
  - **H262 (Alta):** imposibilidad de borrar la única foto de una receta (`RecipeDetailScreen.kt:264`).
  - **H263 (Media):** ofrecer «+ Lista» a miembros sin permiso (`MEMBER`) y carrera en `addMissingToShopping` (`RecipeDetailScreen.kt:248-253`, `RecetasViewModel.kt:930-956`).
  - **H264 (Media):** duplicación sistemática en TalkBack por `semantics` sin limpiar texto y `TextButton` anidado dentro de `Row.toggleable` (`ChatSheet.kt:349`, `RecipeDetailScreen.kt:450-472` y controles nuevos).
  - **H265 (Media):** objetivo táctil de 28 dp en el menú (`MenuScreen.kt:177`) y recortes de texto con letra grande en modo cocina y barra superior (`CookingScreen.kt:412,419`, `RecetasApp.kt:538`).
  - **H266 (Media):** discrepancias factuales en `docs/roadmap.md`, `DESIGN.md`, `CONTINUAR.md` y `HANDOFF.md` (y decisión/documentación sobre la ubicación de Miembros respecto al escritorio).
- **Puede ir a una tarea posterior (no impide aprobar):**
  - **H267–H269 (Bajas):** contraste de texto en `outline` (4,01:1 sobre kraft), pequeños desajustes de copy/estilo («porciones»/«stock», botón Eliminar en notas, oro decorativo en `ChalkDrawing`, `paperFields()`), guarda `totalItemsCount > 0` en `ChatSheet.kt`, `remember(activeFamilyId)` en `selectedListId`, y comprobación de `BehindSystemBars` en Android 15+.
  - **H270 (Media, anterior a esta tarea):** `loadRatings` sin guarda por `recipeId`, `openRecipeId` buscando en `filteredRecipes` y desajuste de tildes/caducados en `filteredRecipes`.
  - **R311 y R312 en Android:** sí conviene llevarlos a una tarea posterior (ver apartado dedicado más abajo).

---

## Hallazgos

### H262 — Alta (introducido por este cambio): Imposible eliminar la foto de una receta cuando solo tiene una
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:264-270`, `319-336`, `527-579`
- **Escenario concreto:** Antes de este cambio (`RecipeScreens.kt`), la tira de miniaturas con `PhotoThumbnail` (cuya pulsación larga abre «Eliminar foto») se mostraba con `if (photos.isNotEmpty())`. En el nuevo `RecipeDetail`, esa sección solo se muestra con `if (photos.size > 1)` (`RecipeDetailScreen.kt:264`), mientras que `Hero` (`319-336`) no tiene acción de borrar y `RecipeMenu` (`527-579`) solo ofrece «Añadir foto». Si una receta tiene una sola foto (p. ej. subida por error), el usuario no puede borrarla nunca; y si tiene dos, tras borrar una queda atrapado con la última.
- **Propuesta mínima:** Añadir «Eliminar foto» (o gestionar fotos) en `RecipeMenu` cuando `photos.isNotEmpty()` —o mostrar la acción sobre la foto de portada / mantener la sección de fotos visible desde `photos.isNotEmpty()`—, de modo que también sea accesible sin depender de una pulsación larga sin etiqueta semántica.

### H263 — Media (introducido por este cambio): «+ Lista» se ofrece a miembros sin permiso y `addMissingToShopping` tiene ventana de cruce entre familias/cuentas
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:248-253` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:930-956`
- **Escenario concreto:**
  1. En `ShoppingListScreen` (`RecetasApp.kt:755`), las acciones de escritura en la compra se ocultan cuando `!isAdmin` porque el servidor rechaza con 403 a los `MEMBER`. En `RecipeDetailScreen.kt:248-253`, `onAddToList` se pasa siempre sin comprobar `viewModel.isAdmin`. Si un `MEMBER` pulsa «+ Lista» en un ingrediente, `addMissingToShopping` crea la lista/producto en Room y emite `"Harina, en la lista «Compra del...»"`, el botón cambia a `"En la lista"`, y acto seguido `syncSoon` recibe 403 y avisa de que solo quienes administran pueden cambiar las listas, dejando un dato local que el miembro no puede editar ni quitar en `Compra`.
  2. En `RecetasViewModel.kt:931-942`, `addMissingToShopping` lee `container.sessionStore.familyId` en vez de recibir `recipe.familyId`, y consulta `repository.shoppingLists.first()` e `itemsFor(open.id).first()` **antes** de comprobar `if (!isActive(familyId))`. Si la familia cambia justo antes de `first()`, puede leer la lista abierta de la otra familia y emitir `"$name ya está en la lista «${open.name}»"` con el nombre de la lista de la otra familia; además no comprueba `open.familyId == familyId` ni `account()`.
- **Propuesta mínima:** En `RecipeDetail`, observar `isAdmin` y pasar `onAddToList = null` cuando `!canEdit`. En `addMissingToShopping`, recibir `recipeFamilyId`, capturar `account()`, verificar `isActive(recipeFamilyId) && account() == account` antes y después de las lecturas suspendidas, y filtrar `open?.takeIf { it.familyId == recipeFamilyId }`.

### H264 — Media (introducido por este cambio): TalkBack duplica textos en los controles nuevos y `IngredientLine` anida un botón dentro de un checkbox
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatSheet.kt:349`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:289-291`, `405`, `450-472`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/PizarraPieces.kt:360-368`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/CookingScreen.kt:363`, `381`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainSections.kt:94`, `109`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ConversationsScreen.kt:130`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MenuScreen.kt:163`, `171`
- **Escenario concreto:**
  1. En Compose, `semantics { contentDescription = ... }` (con o sin `mergeDescendants = true`) **no sustituye** `SemanticsProperties.Text`, sino que lo acumula. Con TalkBack activado: cada burbuja de `ChatSheet` se anuncia dos veces (`"Luis, 10:15: Hola"` + `"Luis"` + `"Hola"` + `"10:15"`); `AddButton` anuncia `"Nueva receta, Receta"`; el botón de cocinar anuncia `"Cocinar, Cocinar"` (pese al comentario de `RecipeDetailScreen.kt:289`); «+ Lista» anuncia `"Añadir Harina a la lista de la compra, Lista"`; el temporizador anuncia `"Quedan 5 minutos y 0 segundos, 05:00"`; `+ 1 min` anuncia `"Un minuto más, 1 min"`; y lo mismo ocurre en `ServingsStepper`, `ChatCard`, `ConversationCard`, `MyAvatar` y `DayRow`.
  2. En `RecipeDetailScreen.kt:450-472` (`IngredientLine`), el `TextButton` de «+ Lista» está anidado **dentro** de una `Row` con `.toggleable(..., role = Role.Checkbox)`. A diferencia de `ShoppingItemRow` (`RecetasApp.kt:950-975`), donde checkbox y acciones son hermanos, aquí hay un botón interactivo dentro de otro control interactivo, lo que dificulta el foco y la activación en TalkBack.
- **Propuesta mínima:** Usar `clearAndSetSemantics { contentDescription = ... }` cuando se sustituye la lectura de un `Text` o contenedor sin acciones hijas (o `contentDescription = null` en el icono cuando el texto ya nombra la acción, como `"Cocinar"`). En `ChatSheet`, no poner `contentDescription` en el `Surface` padre cuando hay `Picture` interactivas dentro (dejar que la columna de texto lleve su semántica limpia y cada foto la suya). En `IngredientLine`, sacar el `TextButton` de «+ Lista» como hermano de la zona `toggleable`, igual que en `ShoppingItemRow`.

### H265 — Media (introducido por este cambio): Objetivo táctil de 28 dp en Menú y recortes de texto con letra grande
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MenuScreen.kt:162`, `177`, `189`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeBookPieces.kt:118`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/CookingScreen.kt:370`, `412`, `419`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:538`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainSections.kt:74-100`
- **Escenario concreto:**
  1. `MenuScreen.kt:177` fuerza `Modifier.size(width = 28.dp, height = 48.dp)` en el `IconButton` de desplegar desayuno y merienda, anulando el mínimo táctil de 48 dp exigido por `DESIGN.md` §4. Además, `MenuScreen.kt:162` baja el alto mínimo a `40.dp` cuando hay más de un plato en la misma comida, y `RecipeBookPieces.kt:118` (`MealRow` en «Hoy») usa `heightIn(min = 40.dp)`.
  2. Con escala de letra grande del sistema (`1.5x–2.0x`): en `CookingScreen.kt:412,419`, los botones «Anterior» y «Siguiente» (`18.sp`, `maxLines = 1` sin `overflow`, en una fila repartida `1 : 1.35`) se recortan en seco en pantallas de 360 dp o en horizontal; y en `CookingScreen.kt:370`, el texto `"de MM:SS"` sí crece con `fontScale` dentro de un aro fijo de `148.dp` en horizontal. En `RecetasApp.kt:538`, el título de la `TopAppBar` (`30.sp`, `maxLines = 1` sin `TextOverflow.Ellipsis`) compartido con hasta 3 iconos se corta sin elipsis. En `MainSections.kt:74-100`, las dos `ChatCard` en fila dejan ~60 dp para la etiqueta cuando muestran badge, partiendo palabras en vertical.
- **Propuesta mínima:** Dar `48.dp` mínimos al `IconButton` de `MenuScreen.kt:177`, a los platos en `MenuScreen.kt:162` y a `MealRow` en `RecipeBookPieces.kt:118`. Añadir `overflow = TextOverflow.Ellipsis` (o permitir ajuste de tamaño/2 líneas) en `CookButtons` y el título de `TopAppBar`, acotar `"de MM:SS"` en `TimerRing` igual que el reloj principal para que no salga del aro en horizontal, y apilar o dar aire a las dos `ChatCard` cuando `fontScale >= 1.4f`.

### H266 — Media (introducido por este cambio): Incoherencias entre código, escritorio y documentación (`docs/roadmap.md`, `DESIGN.md`, `CONTINUAR.md`, `HANDOFF.md`) y búsqueda global oculta en Recetas
- **Ubicación:**
  - `docs/roadmap.md:44-51`
  - `DESIGN.md:158`, `236`
  - `CONTINUAR.md:7579`, `7582`
  - `HANDOFF.md:13`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:547`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ProfileScreen.kt:452`
- **Escenario concreto:**
  1. **Miembros:** `docs/roadmap.md:45` describe los cinco apartados comunes y sitúa *miembros* en **Familia** (como hace el escritorio en PR 62), pero en Android *Miembros* sigue en **Perfil** (`ProfileScreen.kt:452`; `HelpContent.kt:22` y `ConversationsScreen.kt:100` sí reflejan Perfil). Una persona que usa ordenador y móvil buscará Miembros en Familia en Android y no los verá.
  2. **Alcance del 9.4 en `docs/roadmap.md:50-51`:** afirma `"En Android están hechas todas, chats incluidos, a la espera de revisión"` bajo `Pizarra (7 a 9.4)`, aunque en Android siguen sin pasar a Pizarra `LoginScreen`, `HelpSheet`, `OnboardingScreen`, `ThemePickerDialog` y `GlobalSearchScreen` (como sí delimita `HANDOFF.md:9`); además sigue diciendo que el 8.0a/9.3/entrada del escritorio van juntos en una tarea futura pese a estar ya en `main`.
  3. **`DESIGN.md`:** la línea 236 dice que el tachado de tiza se usa en *"ingredientes, pasos y compra"*, pero en Android los pasos no se tachan (`RecipeDetailScreen.kt:482-502`). La línea 158 dice *"número para los mensajes y punto para lo demás, en el apartado y en su pestaña"*, pero en la barra inferior de Android el apartado Familia lleva punto (`UnseenDot`), no número.
  4. **`CONTINUAR.md:7579,7582` y `HANDOFF.md:13`:** dicen que en Android «Inicio desaparece y su sitio lo ocupa «Hoy»», cuando Android nunca tuvo pestaña Inicio (tenía 6 apartados: Recetas, Stock, Lista, Notas, Menú y Perfil); además la entrada nueva de `CONTINUAR.md:7579` está fechada `2026-12-24` debajo de la del `2026-12-25`.
  5. **Búsqueda global:** `RecetasApp.kt:547` oculta la lupa «Buscar en todo» cuando `tab == MainTab.RECIPES`. Como la app abre siempre en Recetas y el buscador del recetario solo busca recetas, encontrar una nota o un producto desde el arranque exige cambiar primero a otro apartado.
- **Propuesta mínima:** Corregir las cuatro afirmaciones documentales en `docs/roadmap.md`, `DESIGN.md`, `CONTINUAR.md` y `HANDOFF.md` para que reflejen exactamente el código (incluido si Miembros se queda en Perfil en Android o se mueve a Familia en una tarea posterior). Mantener visible «Buscar en todo» también en Recetas o aclarar en la ayuda/UI que el buscador del recetario es solo de recetas.

### H267 — Baja (introducido en parte por este cambio y parte anterior): Texto con `MaterialTheme.colorScheme.outline` por debajo de 4,5:1 en Pizarra
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/StockScreens.kt:159` (texto nuevo `"No hay nada a punto de acabarse"` / `"Sin resultados..."`); anteriores en `NotesScreens.kt:141`, `GlobalSearchScreen.kt:47`, `RecipeScreens.kt:125`
- **Escenario concreto:** En Pizarra claro, `outline` (`#66553A`) sobre `Kraft` (`#D6BF97`) tiene un contraste de **4,01:1** (en `AppThemeTest.kt:112` solo se exige `>= 3f`, válido para bordes pero insuficiente para texto normal según el estándar 4,5:1 de `DESIGN.md` §2). En Pizarra oscuro sobre panel (`#22302B`), `outline` (`#83958C`) se queda en **4,25:1**.
- **Propuesta mínima:** Sustituir `MaterialTheme.colorScheme.outline` por `MaterialTheme.colorScheme.onSurfaceVariant` en esos textos, igual que ya hace `RecipeBookScreen.kt:238`.

### H268 — Baja (introducido en parte por este cambio y parte anterior): Detalles de coherencia de textos y estilo Pizarra
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeFormScreen.kt:144` vs. `RecetasViewModel.kt:107`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/NotesScreens.kt:252`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeBookPieces.kt:258,267,278`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:509`, `GlobalSearchScreen.kt:66,75`, `RecetasViewModel.kt:1134,1141,1173` (anteriores, visibles ahora frente al renombrado a Despensa)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatSheet.kt:497`, `ShoppingEditors.kt:154,161,195`, `RecipeScreens.kt:99`
- **Escenario concreto:**
  1. `RecipeFormScreen.kt:144` cambia la etiqueta «Porciones» a «Raciones», pero el error de validación `INVALID_RECIPE_NUMBER` (`RecetasViewModel.kt:107`) sigue diciendo «Las porciones y los minutos deben ser números enteros».
  2. En `NoteDetail` (`NotesScreens.kt:252`), el botón «Eliminar» no usa `MaterialTheme.colorScheme.error`, a diferencia de `StockDetail` (`StockScreens.kt:282`) y de `DESIGN.md` §7.
  3. `ChalkDrawing` (`RecipeBookPieces.kt:258,267,278`) pinta adornos en `board.active` (oro de tiza) y trazos en `board.chalk`, contradiciendo «La regla del oro» (`DESIGN.md` §2) y «dibujo en tiza gastada» (§7).
  4. La búsqueda global (`RecetasApp.kt:509`, `GlobalSearchScreen.kt:75`) y los avisos de `RecetasViewModel.kt:1134-1173` siguen diciendo «Stock» / «Artículo de stock» (y `GlobalSearchScreen.kt:66` imprime `recipe.difficulty` sin traducir, p. ej. `EASY`).
  5. Algunos campos (`EditDialog` en `ChatSheet.kt:497`, «Nombre»/«Unidad»/«Renombrar» en `ShoppingEditors.kt` y el comentario de `RatingsSection`) no aplican `colors = paperFields()`.
- **Propuesta mínima:** Alinear esos textos («Raciones», «Despensa», `difficultyLabel`), poner color `error` en `NoteDetail`, pasar `ChalkDrawing` a `board.chalkMuted`/`board.chalk` y unificar `paperFields()`. Puede resolverse en esta ronda o en una tarea M/L posterior.

### H269 — Baja (introducido por este cambio): Guardas defensivas menores y riesgo de márgenes en Android 15+
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatSheet.kt:312`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:756`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:151`
- **Escenario concreto:**
  1. `ChatSheet.kt:312` ejecuta `listState.scrollToItem(info.totalItemsCount - 1)` sin comprobar `info.totalItemsCount > 0`; si alguna vez se dispara con lista vacía, `scrollToItem(-1)` lanza `IllegalArgumentException`.
  2. `ShoppingListScreen` (`RecetasApp.kt:756`) usa `remember` sin clave `activeFamilyId` en `selectedListId`: si se abre una lista en familia A, se pasa a B y luego se vuelve a A, reabre automáticamente esa lista (distinto a receta, nota y producto).
  3. `BehindSystemBars.onDispose` (`RecipeDetailScreen.kt:151`) llama a `ViewCompat.dispatchApplyWindowInsets(view, WindowInsetsCompat.CONSUMED)` para evitar el doble margen en Android 13/14 cuando `setDecorFitsSystemWindows(true)` deja de avisar a Compose. En Android 15+ con edge-to-edge forzado (`targetSdk >= 35`), donde `setDecorFitsSystemWindows(true)` se ignora, despachar `CONSUMED` podría poner el margen superior a 0 y dejar la `TopAppBar` bajo la barra de estado al cerrar una receta.
- **Propuesta mínima:** Añadir `&& info.totalItemsCount > 0` en `ChatSheet.kt:312`, usar `remember(activeFamilyId)` en `selectedListId`, y anotar como comprobación obligatoria probar `BehindSystemBars` en un emulador Android 15 antes de publicar o subir `targetSdk`.

### H270 — Media (anterior a esta tarea, más visible tras este cambio): Estado residual de valoraciones, navegación desde Menú con filtro de despensa activo y filtro de despensa sin normalizar
- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1221-1228` y `RecipeDetailScreen.kt:217-226`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:657` y `RecipeBookScreen.kt:96-101`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:202-222`
- **Escenario concreto:**
  1. `loadRatings(recipeId)` no limpia `_recipeRatings` al cambiar de receta ni comprueba que la respuesta siga correspondiendo a la receta abierta. Con la media visible ahora en la cabecera del detalle (`RecipeDetailScreen.kt:217-226`), abrir una segunda receta sin conexión (o mientras carga) enseña la nota media y comentarios de la receta anterior.
  2. Pulsar «Ver receta» desde el menú semanal establece `navigateToRecipeId`, que `RecipeList` (`RecipeBookScreen.kt:96-101`) busca en `filteredRecipes` (`RecetasApp.kt:657`), no en `viewModel.recipes`. Si el usuario dejó activo «Con lo que hay en casa», la receta del menú no se abre y queda pendiente hasta que desactive el filtro.
  3. `filteredRecipes` (`RecetasViewModel.kt:211-217`) compara nombres con `lowercase().trim()` sin normalizar tildes y sin excluir productos caducados o con cantidad `0`, a diferencia de `pantryState` y `useSoon`.
- **Propuesta mínima:** Aplazable a una tarea posterior (es comportamiento heredado): guardar el `recipeId` activo en `loadRatings`, buscar `openRecipeId` en `viewModel.recipes` y alinear `filteredRecipes` con `ShoppingSuggestions.normalize` y exclusión de caducados/cero.

---

## Respuesta sobre cada punto del ámbito

1. **¿La familia encuentra todo lo que había con cinco apartados?** Casi todo, con tres reservas: (a) **se perdió el borrado de la única foto de una receta** (H262); (b) **Miembros** sigue en Perfil en Android mientras en el escritorio y en `docs/roadmap.md` está en Familia (H266); (c) «Buscar en todo» desaparece en la pestaña Recetas, que es la pantalla de arranque (H266).
2. **¿Los textos se entienden?** Sí: son claros, cercanos y sin jerga técnica (las fechas en palabras, «Avisar cuando queden», el menú semanal y los chats ganan mucho), con pequeños restos por alinear («porciones» en el error del formulario y «stock» en búsqueda global y avisos de `RecetasViewModel`, H268).
3. **¿Siguen `DESIGN.md` y son coherentes con el escritorio?** Muy buen nivel general en paleta, tipografía, 17 temas (`withOwnPaper()`), `paperCard`, `FramedBoard`, `chalkWriting`, `FilterTag`/`FactTag`, chats y modo cocina. Las desviaciones concretas respecto a `DESIGN.md` y el escritorio están en H265 (28 dp), H266 (Miembros, tachado de pasos, badge de Familia, pantallas 9.4 aún pendientes), H267 (`outline` en texto) y H268 (`ChalkDrawing` y botón Eliminar en notas).
4. **¿Lector de pantalla, letra grande, claro y oscuro?** En claro y oscuro (17 temas) el contraste base está bien verificado por `AppThemeTest`, salvo los textos en `outline` (H267). Con TalkBack y con letra grande hay problemas concretos que conviene corregir antes de publicar (H264 y H265).
5. **¿Queda algún camino por el que se vea, cuente o use algo de otra cuenta o familia?** No hay fuga de datos entre cuentas ni familias de terceros. El manejo de `unreadOfAll`/`ownConversations`/`foreignConversations`/`unresolvedConversations`, `activityClock`, `OpenFamilyChat`/`OpenPrivateChat`, `account()` y `remember(activeFamilyId)` cierra las vías principales. Los únicos flecos encontrados son la ventana estrecha en `addMissingToShopping` (H263) y el detalle menor de `selectedListId` (H269).
6. **Opinión sobre R311 y R312 en Android (para tarea posterior):** **Sí, debe ir a una tarea posterior** (no bloquea esta revisión porque el mecanismo de novedades es anterior a ella):
   - **Equivalente a R312:** en Android, al recibir un aviso en vivo (`onActivityPing`), Room todavía no tiene el dato remoto hasta que se sincroniza; pulsar el apartado apaga el punto y avisa al servidor (`markSectionSeen`) aunque el usuario aún no haya descargado ni visto el cambio (o aunque esté offline y `tellSectionSeen` falle en silencio). Además, `loadFamilyActivity()` solo se llama al abrir Perfil o al cambiar de familia (`ProfileScreen.kt:357`, `RecetasViewModel.kt:471`), no al arrancar la app (`RecetasApp.kt:150-156`) ni en `refresh()`, por lo que novedades hechas con la app cerrada no aparecen hasta entrar en Perfil.
   - **Equivalente a R311:** `loadConversations()` y `loadFamilyActivity()` ya están protegidas contra respuestas fuera de orden en esta tarea, pero `loadRatings()` (H270), `loadFamilyMembers()`, `loadPresence()`, `loadFamilyStats()` y `loadUserRecipeRankings()` siguen sin numerar consultas dentro de la misma familia.

---

## Validación

### Ejecutada en esta revisión (solo lectura)
- Revisión íntegra del rango `53ca3d38ce47b29bc0dfa81e16266009eaad34ab..de79490052c1fb1b0ca3d9a58b5fc6e6b8c2b261` en `diff-tarea.patch` (10.336 líneas).
- Lectura completa de todos los archivos fuente y pruebas listados en `fuentes/` (`CONTINUAR.md`, `DESIGN.md`, `HANDOFF.md`, `roadmap.md`, `HelpContent.kt`, `ChatScreen.kt`, `ChatSheet.kt`, `ConversationsScreen.kt`, `CookingScreen.kt`, `GlobalSearchScreen.kt`, `MainSections.kt`, `MenuScreen.kt`, `NotesScreens.kt`, `PizarraPieces.kt`, `PrivateChatScreen.kt`, `ProfileScreen.kt`, `RecetasApp.kt`, `RecetasViewModel.kt`, `RecipeBook.kt`, `RecipeBookPieces.kt`, `RecipeBookScreen.kt`, `RecipeCovers.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `RecipeKitchen.kt`, `RecipeScreens.kt`, `SharedComposables.kt`, `ShoppingEditors.kt`, `StockScreens.kt`, `WeekBoard.kt`, `AppTheme.kt`, `Pizarra.kt` y las 12 clases de pruebas de `ui/` y `ui/theme/`).
- Cotejo de `evidencia.json`, `log.txt`, `tests.txt` (550 pruebas Android, 0 omitidas, 0 fallos) y `scan.txt` (Semgrep 0 hallazgos, TruffleHog 3 falsos positivos conocidos en tests/documentación).
- Cálculo manual de contraste WCAG para los pares nuevos y `outline` sobre `Kraft` y panel de noche.

### No ejecutada
- Sin ejecución de comandos ni suite de Gradle (revisión en solo lectura por encargo).
- Sin inspección de los archivos en `capturas/` ni `mutaciones/` (el encargo no enumera sus nombres de archivo y no hay listado de directorios disponible en modo solo lectura sin comandos).
- Sin prueba en dispositivo físico, con TalkBack real, ni en Android 15 o posterior (tampoco ejecutada por el implementador, declarada en `HANDOFF.md`).
