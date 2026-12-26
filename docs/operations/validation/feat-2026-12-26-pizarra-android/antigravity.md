Commit: 70443cc33b6b11f9395b962b225dbf992e9987d8
Evidencia-SHA256: 174d0fce7792eb00077bbb4b53de0d3fcd7e417958226c88e938b96240ca684b
Veredicto: APROBADA

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

---

## Resumen de dictamen

**Ronda 2 de 3 sobre el rango completo (`53ca3d3..70443cc`) de `feat-2026-12-26-pizarra-android`.** Los cuatro hallazgos atendidos tras la ronda 1 quedan cerrados: **H277** y **H278** quedan resueltos (verificado visualmente en `capturas/hoy.png` y `capturas/hoy-2x.png`, en el código y en las pruebas), y las correcciones de **R327** y **R328** cierran el desfase al cambiar de familia y la accesibilidad vertical del formulario de notas sin abrir regresiones ni rutas nuevas de fuga entre cuentas o familias. En el rango completo, los cinco apartados conservan toda la funcionalidad con textos claros, fidelidad a `DESIGN.md`, buen comportamiento con lector de pantalla, letra grande, claro y oscuro, y aislamiento consistente entre cuentas y familias.

### Qué impide aprobar vs. qué puede ir a una tarea posterior

- **Impide aprobar:** Nada (`0` Bloqueantes, `0` Altas, `0` Medias, `0` Bajas nuevas).
- **Puede ir a una tarea posterior (ya trazado, no bloquea fusionar en `main`, que no despliega servidor ni saca versión):**
  - **R329 (Media, introducido por la nueva pestaña Planificar):** pasar de Compra a Menú y volver descarta la lista abierta y el texto escrito en «Añadir producto». Aplazado al sprint 3.2 y anotado en `HANDOFF.md` y `CONTINUAR.md`.
  - **Aplazados anteriores a esta tarea:** filtro «Con lo que hay en casa» sin normalizar tildes ni excluir caducados o cantidad cero (H270.3), R311 y R312 en el escritorio (sprint 5), consultas sin numerar de miembros, presencia, estadísticas y ranking, y residuos declarados (3.1, 3.2, 5, 6.1 y 6.2).
  - **Validación física obligatoria antes de publicar versión:** teléfono real, navegación y locución real con TalkBack, `Hyphens.Auto` con diccionarios de español del dispositivo y comportamiento de `BehindSystemBars` y teclado en Android 15 o posterior.

---

## 1. Dictamen sobre H277, H278, R327 y R328

| Hallazgo | Estado | Comprobación en `70443cc` |
|---|---|---|
| **H277** | **Cerrado** | `TodayBoard` (`RecipeBookPieces.kt:83-100, 129-157`) pasa las cabeceras «Hoy / fecha» y «Gastar pronto / Ver recetas» a `FlowRow(Arrangement.SpaceBetween)` y, desde `fontScale >= 1.4f`, apila en `MealRow` la fila comida/tiempo encima del título del plato (dejando espacio debajo de los guiones si está vacío). En `capturas/hoy.png` (1x) la disposición no cambia y conserva la alineación, el subrayado en oro de «Comida» y la jerarquía; en `capturas/hoy-2x.png` (2x), «Desayuno / 10 min», «Tostadas con tomate», «Comida / 1 h 10 min», «Lentejas con verduras», «Cena», «Gastar pronto» y «Ver recetas >» se leen completos sin recortes ni particiones. Cubierto a `320 × 640 dp` con `2x` y medición nativa en `SpokenOnceTest.kt:129-145` y mutaciones `h10`–`h11`. *(Detalle menor preexistente, sin bloqueo: en `RecipeBookPieces.kt:102-105`, la fila de «Gastar pronto» no lleva separación explícita entre el nombre del producto y la caducidad si el nombre llega a los puntos suspensivos.)* |
| **H278** | **Cerrado** | `ConfirmDialog` (`ChatSheet.kt:498-513`) lee `LocalHapticsEnabled.current` y condiciona `performHapticFeedback` (`508`) al ajuste, igual que el resto de confirmaciones de borrado de la app (`NotesScreens.kt:198`, `StockScreens.kt:211`, `ProfileScreen.kt:140, 211`, `RecetasApp.kt:836, 868`, `RecipeBookScreen.kt:252`, `RecipeDetailScreen.kt:361`, `CookingScreen.kt:140`). Queda declarado que no tiene prueba unitaria propia; resulta proporcional al cambio de dos líneas. |
| **R327** | **Cerrado, sin regresiones** | `RecetasViewModel.activeFamilyId` (`RecetasViewModel.kt:190`) expone directamente `container.sessionStore.familyIdFlow` sin `stateIn` intermedio, eliminando el desfase de un fotograma respecto a la sesión. `collectOf` (`SharedComposables.kt:36-39`) filtra por `familyOf(it) == active` con `remember(rows, active)` (fallo cerrado si `active == null`) en todos los puntos que consumen `recipes`, `filteredRecipes`, `stockItems`, `shoppingLists`, `notes` y `menuItems`: `RecetasApp.kt:416-423`, `RecipeBookScreen.kt:100, 205-207` y `ProfileScreen.kt:434`. Los mapas indexados por `recipeId` (`recipeCovers`, `favoriteIds`, `ingredientNames`) solo se consultan con identificadores de recetas ya filtradas por `collectOf`, por lo que no pueden exponer datos de otra familia. Además, `key(activeFamilyId)` en `RecipeBookScreen.kt:142` desmonta `SharedTransitionLayout`, `AnimatedContent`, `RecipeDetail` y `RecipeMenu` en el acto sin animación de salida, lo que refuerza el aislamiento frente al enfoque anterior (ya no se dibuja ni un instante la receta saliente) y hace innecesarios `here` y `Modifier.unattended()`. Al desmontarse el subárbol también se restauran correctamente `fullScreen` (`DisposableEffect` en `RecipeBookScreen.kt:111-114`) y las barras del sistema (`BehindSystemBars` en `RecipeDetailScreen.kt:150-169`). Cubierto en `FamilyChangeScreenTest.kt:340-418`, `RecipeDetailScreenTest.kt:207-230` y mutaciones `h1`–`h8` y `h12`. *(Observación de cobertura, no defecto: `mientrasLlegaLoDeLaFamiliaNuevaNoSeVeLoDeLaAnterior` no afirma explícitamente la ausencia de «1 receta» en `Perfil`, aunque `ProfileScreen.kt:434` sí aplica `collectOf`.)* |
| **R328** | **Cerrado, sin regresiones** | `NoteForm` (`NotesScreens.kt:277`) añade `Modifier.verticalScroll(rememberScrollState())`, quedando acotado al espacio disponible bajo las tarjetas de chat en `FamilyScreen` y permitiendo llegar siempre a «Guardar» y «Cancelar». El desplazamiento vertical convive con `PullToRefreshBox` igual que en `NoteDetail` y `MenuScreen`. Cubierto con la composición completa `FamilyScreen { NotesScreen(...) }` a `320 × 568 dp` y `2x` en `FamilyChangeScreenTest.kt:421-435` y mutación `h9`. *(El formulario de despensa `StockForm` sigue sin desplazamiento vertical: es anterior a esta tarea y ya está planificado en el sprint 3.2.)* |

---

## 2. Hallazgos (numerados desde H279)

**Ninguno.** No se han identificado nuevos hallazgos (Bloqueantes, Altas, Medias ni Bajas) introducidos por `5a5f8a6..70443cc` ni pendientes sin trazar en el rango completo `53ca3d3..70443cc`.

---

## 3. Dictamen sobre el rango completo (`53ca3d3..70443cc`)

### 3.1. Navegación con cinco apartados y claridad de textos
- **Cinco apartados (`Recetas`, `Planificar`, `Despensa`, `Familia`, `Perfil`):** todas las funciones siguen accesibles sin pérdida. *Recetas* reúne la pizarra «Hoy» (tocar un hueco lleva a Planificar; tocar un plato abre la receta aunque el filtro de despensa la oculte; «Gastar pronto → Ver recetas» activa el filtro de casa), buscador sin tildes en títulos/descripciones/ingredientes, etiquetas combinables, ordenación, detalle con raciones/despensa/`+ Lista`/valoraciones y modo cocina. *Planificar* agrupa *Menú* y *Compra* con selector partido persistente (`rememberSaveable`). *Despensa* conserva búsqueda, filtros («Lo que caduca antes», «Queda poco»), caducidades en palabras, detalle y formulario. *Familia* agrupa *Chat familiar* y *Chat privado* con sus contadores arriba y *Notas* debajo, explicando en `ConversationsScreen` cómo abrir el primer privado desde Perfil → Miembros. *Perfil* mantiene datos personales, cambio y creación de familia, «En casa», ranking, Miembros (con presencia y acceso a privado), Ajustes (Tema/sonido/hápticos, Centro de ayuda, Buscar actualizaciones y Servidor plegable), Cuenta y Cerrar sesión. «Buscar en todo» y «Actualizar» están disponibles en los cinco apartados; «Salir de la aplicación» se retira de forma coherente en Android.
- **Textos y ayuda:** tono natural, claro y sin tecnicismos («1½ l», «¼ kg», «Caduca mañana», «Queda 1 por comprar», «Gastar pronto»). `HelpContent.kt` coincide con los rótulos y comportamientos reales de la interfaz, incluida la corrección del menú (añadir otro plato a la misma comida).

### 3.2. Fidelidad a `DESIGN.md` e inspección de `capturas/`
Todas las pantallas migradas respetan la paleta, tipografía, regla del oro (incluida la excepción documentada del toque en los dibujos de tiza), desgaste de tiza (`chalkWriting()` conserva al menos 120/255 ≈ 47 %) y contrastes >= 4,5:1 en los 17 temas (`AppThemeTest.kt`). Inspección directa de las 13 capturas de `capturas/`:
- `hoy.png` y `hoy-2x.png`: pizarra «Hoy» enmarcada en roble, día y comida actual en oro con subrayado a pulso, huecos discontinuos, «Gastar pronto» y «Ver recetas >» legibles tanto a 1x como a 2x sin recortes (H277 cerrado).
- `menu.png` y `menu-1.5x.png`: pizarra semanal fiel a `DESIGN.md`, hoy recuadrado a pulso en oro, y «Desayuno  Tostadas» en una sola línea a 1,5x.
- `ingredientes.png`, `ingredientes-2x.png` e `ingredientes-noche.png`: contraste claro y oscuro nítido, círculos continuos/discontinuos, fracciones (`¼ l`), `+ Lista` / `En la lista` y tachado de tiza sin recortes a 2x.
- `familia.png` y `familia-2x.png`: fichas de papel sobre estraza, insignias doradas con tinta y apilado vertical limpio a 2x (`fontScale >= 1.4f`).
- `cocina-2x.png`: «Anterior» y «Siguiente» ajustan su tamaño en una sola línea sin cortes a 2x. *(La flecha oscura del arnés aislado no ocurre en la app, donde `CookingScreen.kt:207` provee `LocalContentColor provides board.chalk`.)*
- `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`: aro dorado con desgaste de tiza sobre cifras alineadas (`tnum, lnum`), mismo tamaño y centrado del reloj en 1x y 2x, y botones «+ 1 min» y «Empezar» legibles en una sola línea incluso girado (`231 dp`, `2x`).

### 3.3. Lector de pantalla, letra grande, claro y oscuro
- **Lector de pantalla:** sin duplicaciones ni botones atrapados en casillas (`AddButton`, `UnreadBadge`, `MyAvatar`, `RecipeDetail` con `clearAndSetSemantics` en valoración media, `+ Lista` fuera de la casilla `Role.Checkbox` y cantidad en `stateDescription`, `ChatSheet` con autor oculto a accesibilidad y fotos tocables aparte, `MenuScreen` con día/comida y zonas táctiles >= 48 dp, `ProfileScreen` con presencia por forma y texto, y encabezados `heading()`). En `MealRow` (`TodayBoard`) se mantiene la semántica fusionada a 1x y 2x. Pendiente verificar con TalkBack real.
- **Letra grande:** `TodayBoard`, `NoteForm`, `FamilyScreen`, `CookingScreen`, `MenuScreen` e `IngredientLine` responden sin cajas de alto fijo ni recortes (`SpokenOnceTest` y `FamilyChangeScreenTest` en modo nativo; barra inferior limitada a 1,15x para preservar los cinco rótulos). `Hyphens.Auto` sigue pendiente de comprobar en teléfono real con diccionarios de español.
- **Claro y oscuro:** bien diferenciados en papel/kraft y pizarra nocturna (bordes de noche en mensajes propios y en `Face`, barras del sistema coordinadas con `BoardSystemBar` y `BehindSystemBars`). Pendiente comprobar en Android 15+.

### 3.4. Aislamiento entre cuentas y familias
No queda en el rango ningún camino que muestre, escriba o anuncie datos de otra cuenta o familia:
- **Listas en caché al cambiar de familia:** `activeFamilyId` refleja `sessionStore.familyIdFlow` sin retardo, y `collectOf` filtra por familia activa todas las listas Room en `RecetasApp`, `RecipeBookScreen` y `ProfileScreen`. Los `Crossfade` de `NotesScreen` y `StockList` leen `filtered` ya filtrado durante el desvanecimiento; los chats, diálogos, hoja del menú, lista abierta de la compra, receta abierta y modo cocina se cierran al instante (`remember(activeFamilyId)` / `key(activeFamilyId)`).
- **Detalle y «+ Lista»:** `household` etiqueta la familia de despensa y lista abierta; `addMissingToShopping` y `addToListOrNew` escriben siempre en `recipe.familyId`, revalidan familia, cuenta y rol antes y al final de la transacción (con rollback si algo cambia) y muestran sus avisos por `familyMessage` cancelado al cambiar de familia.
- **Estado de ViewModel y tiempo real:** `enterFamily()` y `sessionEnded()` limpian de forma síncrona el estado en memoria de la familia anterior (`clearFamilyScopedState()` + `stopChatBadge()`). Valoraciones (`loadRatings`, `submitRating`), conversaciones privadas (distinguiendo propias, ajenas y sin resolver, ordenadas por `request > conversationsShown`), avisos de sección (`markSectionSeen` sin confirmación tardía, con cierre de búsqueda en `RecetasApp.kt:599-603`) y formularios (`FormOwner`) comprueban familia y cuenta.
- **Filtro por despensa (`filteredRecipes`, anterior a esta tarea):** si `_filterByStock` está activo en el instante de cambiar de familia y las recetas de B llegan antes que la despensa de B, la combinación podría filtrar brevemente recetas de B con nombres de despensa de A hasta llegar la despensa de B, pero nunca muestra filas de A (filtradas por `collectOf`).

### 3.5. Coherencia documental (`CONTINUAR.md`, `DESIGN.md`, `docs/roadmap.md`, `HANDOFF.md`)
Los cuatro documentos coinciden con el comportamiento real del código en `70443cc`:
- `CONTINUAR.md:7579-7591` recoge con fidelidad el alcance completo, la corrección de cambio de familia, el desplazamiento de notas, la pizarra «Hoy» a letra doble y el aplazamiento de R329 al 3.2, aclarando que no saca versión. *(Errata menor no bloqueante en línea 7591: «y «atrás» y girar en los formularios (3.1) y no perder…» repite «y».)*
- `DESIGN.md` concuerda con la paleta, tipografía, regla del oro y su excepción, `chalkWriting()`, `paperCard`, etiquetas, tachado de 240 ms y componentes Android.
- `docs/roadmap.md:44-50` refleja fielmente lo cubierto (8.0b a 9.3 y perfil), lo pendiente de 9.4, la ubicación de Miembros en Perfil y el nivel H. *(Nota menor no bloqueante: la fila 3.2 en `docs/roadmap.md:27` todavía menciona el desplazamiento de «despensa y notas», aunque `NoteForm` ya se desplaza desde esta ronda; `HANDOFF.md` es la fuente viva del estado en curso.)*
- `HANDOFF.md` concuerda con `log.txt`, `evidencia.json`, `tests.txt` (597 pruebas), `scan.txt`, `mutaciones/resultados.txt` (73/73), los hallazgos resueltos en ronda 1 y 2, el aplazamiento de R329, la falta de prueba propia de H278 y las validaciones físicas pendientes.

---

## 4. Validación

### Ejecutada en esta revisión (solo lectura)
- Lectura de `encargo-antigravity.md`, `diff-correccion.patch` (598 líneas), `ronda1-codex.md`, `ronda1-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/errores.mjs` y `mutaciones/resultados.txt`.
- Lectura íntegra de los archivos de producción, documentación y pruebas en `fuentes/`: `CONTINUAR.md` (entrada actual), `DESIGN.md`, `roadmap.md`, `HANDOFF.md`, `SharedComposables.kt`, `RecipeBookPieces.kt`, `RecipeBookScreen.kt`, `RecipeBook.kt`, `RecipeDetailScreen.kt`, `RecipeKitchen.kt`, `RecipeCovers.kt`, `RecipeScreens.kt`, `RecipeFormScreen.kt`, `RecipeInput.kt`, `RecetasApp.kt`, `RecetasViewModel.kt`, `Repositories.kt` (`ShoppingListRepository`, `FamilyMemberRepository`, `FamilyNoteRepository`, `FavoriteRepository`, `AuthRepository`), `MainSections.kt`, `MenuScreen.kt`, `WeekBoard.kt`, `CookingScreen.kt`, `NotesScreens.kt`, `StockScreens.kt`, `ShoppingEditors.kt`, `ProfileScreen.kt`, `GlobalSearchScreen.kt`, `ChatSheet.kt`, `ChatScreen.kt`, `PrivateChatScreen.kt`, `ConversationsScreen.kt`, `PizarraPieces.kt`, `Pizarra.kt`, `AppTheme.kt`, `HelpContent.kt`, y las pruebas `FamilyChangeScreenTest.kt`, `RecipeDetailScreenTest.kt`, `SpokenOnceTest.kt`, `ChatSheetScreenTest.kt`, `ChatSheetTest.kt`, `FamilyInViewTest.kt`, `RecetasViewModelTest.kt`, `ConcurrentEditSyncTest.kt` (pruebas R324), `NewItemFormsRenderTest.kt`, `ShoppingScreenTest.kt`, `RecipeBookTest.kt`, `RecipeKitchenTest.kt`, `WeekBoardTest.kt`, `SystemBarsTest.kt` y `AppThemeTest.kt`.
- Inspección visual directa de las 13 imágenes de `capturas/`: `hoy.png`, `hoy-2x.png`, `menu.png`, `menu-1.5x.png`, `ingredientes.png`, `ingredientes-2x.png`, `ingredientes-noche.png`, `familia.png`, `familia-2x.png`, `cocina-2x.png`, `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`.
- Comprobación de `evidencia.json` (`commit` `70443cc33b6b11f9395b962b225dbf992e9987d8`, `base_commit` `53ca3d38ce47b29bc0dfa81e16266009eaad34ab`, `supersedes` `["feat-2026-12-25-pizarra-android"]`, 48 `owned_paths`, perfil `android` con `exit_code: 0`), recálculo manual de las 50 clases de `tests.txt` (**597 pruebas, 0 omitidas, 0 fallos, 0 errores**), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI de ejemplo no verificadas, 0 bloqueantes) y `mutaciones/resultados.txt` (**73 de 73** detectadas).
- Revisión estática de aislamiento entre cuentas/familias, permisos y concurrencia en todas las rutas del rango (controles aplicables de seguridad en cliente).

### No ejecutada
- Sin ejecución de comandos, Gradle, compilación, pruebas unitarias, mutaciones ni escaneos independientes (encargo en solo lectura sin comandos).
- Sin cálculo independiente del SHA-256 de `evidencia.json` ni verificación directa fuera de `C:/tmp/w7/.superpowers/revision-63s2/`.
- Sin prueba en teléfono real, con TalkBack, con diccionarios reales de `Hyphens.Auto` ni en Android 15 o posterior (también sin ejecutar por el implementador, declarado en `HANDOFF.md` y `CONTINUAR.md`).
- Sin ejecución automatizada de `owasp-compliance-checker` (no disponible en esta sesión).

No se han modificado archivos, creado commits ni lanzado subagentes.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
