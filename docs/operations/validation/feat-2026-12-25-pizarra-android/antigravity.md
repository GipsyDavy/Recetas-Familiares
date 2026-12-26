Commit: 5f246b297984db2422d656b56f6771b8d3604bc4
Evidencia-SHA256: 01f695b8e6a016bf5933fe6bd983e64b85aa6b62a871c26ffb07c53e1c7085f5
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

---

## Resumen de dictamen

**Ronda 2 de 3.** Todas las causas que impidieron aprobar en la ronda 1 (H262 a H266, además de R314 a R318) y las mejoras menores H267–H269 y puntos 1–2 de H270 están correctamente resueltas y cubiertas por pruebas y mutaciones. No queda ningún hallazgo bloqueante, alto ni medio que impida aprobar.

### Qué impide aprobar vs. qué puede ir a una tarea posterior

- **Impide aprobar:** Nada (`0` Bloqueantes, `0` Altas, `0` Medias).
- **Puede ir a una tarea posterior (reservas de severidad Baja y comprobaciones previas a publicar):**
  - **H271 (Baja, introducido por este cambio):** en `TimerRing` (`CookingScreen.kt:354-368`), `lineHeight` de `displayLarge` y `bodyMedium` sigue en `sp` sin dividir por `fontScale`, desplazando/apretando `"de MM:SS"` en horizontal con letra al doble.
  - **H272 (Baja, introducido por este cambio):** dos pequeños restos de texto duplicado con TalkBack en `RecipeDetailScreen.kt:233` (valoración media) y `489, 502` (nota de despensa en `IngredientLine`).
  - **H273 (Baja, introducido por este cambio):** `BehindSystemBars` (`RecipeDetailScreen.kt:154`) solo consulta `SDK_INT < 35`; comprobar en Android 15 real antes de publicar si el APK sigue con `targetSdk < 35`.
  - **Ya aplazados y bien trazados:** punto 3 de H270 (filtro de despensa sin normalizar tildes ni excluir caducados/cero, anterior), R311 y R312 en escritorio (sprint 5), consultas sin numerar de miembros/presencia/estadísticas/ranking, y residuos declarados (3.1, 3.2, 5, 6.1 y 6.2).
  - **Comprobación física pendiente antes de sacar versión:** teléfono real, TalkBack, `Hyphens.Auto` con diccionarios de dispositivo y Android 15 o posterior.

---

## Estado de H262 a H270 (y R314 a R318 en diseño y riesgo)

| ID | Estado | Verificación en `5f246b2` |
|---|---|---|
| **H262 / R317** | **Cerrado** | `RecipeDetailScreen.kt:282` muestra la tira de fotos desde `photos.isNotEmpty()`; `RecipeScreens.kt:58-60` abre el menú de «Eliminar foto» con toque simple además de pulsación larga y añade `contentDescription` accesible. Probado en `RecipeDetailScreenTest.laUnicaFotoSePuedeBorrar` (transición de 2 a 1 foto) y mutación `d4`. |
| **H263 / R314 / R315** | **Cerrado** | `RecipeDetailScreen.kt:186-189,211,264-270,319,455-457` restringe «+ Lista» a `isAdmin`, bloquea toques y accesibilidad en la receta saliente (`Modifier.unattended()` con `PointerEventPass.Initial` y `clearAndSetSemantics`) y cierra `RecipeMenu` al cambiar de familia. `RecetasViewModel.kt:937-972` recibe `familyId`, fija `account()`, filtra listas por `familyId` y revalida `sameOwner()` y rol vigente tras cada suspensión antes de escribir o emitir mensajes. Probado en `RecetasViewModelTest` y `RecipeDetailScreenTest` (mutaciones `c1`–`c5`, `d1`, `d5`, `d6`, `d8`). |
| **R316** | **Cerrado** | `RecetasViewModel.kt:1398-1449` separa `activityAnsweredAt` y `openedUntold`: toda respuesta anterior a una ya aplicada se descarta entera, un ping nuevo borra `openedUntold`, y `tellSectionSeen` solo se envía una vez por apertura real sin novedad visible. Verificado en `RecetasViewModelTest` (mutaciones `c6`–`c8`, `a1`–`a4`). |
| **R318** | **Cerrado** | `RecetasViewModel.kt:147` distingue `pantry = null` (sin cargar) de `emptyList()` (despensa vacía); `RecipeDetailScreen.kt:254-269` permite apuntar con despensa vacía sin ensuciar cada línea con «falta», y oculta el botón mientras no se ha leído. `HelpContent.kt:33` aclarado. Mutaciones `c11`, `d2`, `d3`. |
| **H264** | **Cerrado** | «+ Lista» sale fuera del checkbox en `IngredientLine` (`RecipeDetailScreen.kt:480-523`), pasando la cantidad a `stateDescription` y silenciando el `Text` exterior; `clearAndSetSemantics` aplicado en `ServingsStepper`, `IngredientLine`, `TimerRing`, `ChalkButton`, `UnreadBadge`, `MyAvatar`, `DayRow` y `MealRow`; en `ChatSheet.kt:384-390,424-432` el autor queda oculto a accesibilidad, el mensaje se lee una sola vez y cada foto tiene `contentDescription` propia (también cargando o con error). Nota: `SpokenOnceTest.losBotonesDeAnadir` confirma que `ExtendedFloatingActionButton` en Material 3 ya limpia internamente la semántica del `text`, por lo que `AddButton` y «Cocinar» no duplicaban. Quedan solo dos detalles mínimos (H272). |
| **H265** | **Cerrado (con H271 Baja)** | 48 dp en la flecha y platos del menú (`MenuScreen.kt:183,204`, alineando cabeceras y desplegables a `end = 54.dp`) y en `MealRow` (`RecipeBookPieces.kt:122`); `CookButtons` usa `TextAutoSize.StepBased` (probado a `2f` en `w320dp`); `TopAppBar` lleva `TextOverflow.Ellipsis` (`RecetasApp.kt:542`); las `ChatCard` se apilan desde `fontScale >= 1.4f` (`MainSections.kt:83`); `Hyphens.Auto` en platos e ingredientes. En `TimerRing` falta escalar `lineHeight` (H271). |
| **H266** | **Cerrado** | «Buscar en todo» visible en los cinco apartados (`RecetasApp.kt:549-557`, mutación `e8`); `docs/roadmap.md:44-50`, `DESIGN.md:118,172,185,236`, `CONTINUAR.md:7579-7588` y `HANDOFF.md:9-24` reflejan el código real (incluida la ubicación de Miembros en Perfil en Android, las pantallas 9.4 pendientes, el badge de Android, el tachado y la fecha cronológica). |
| **H267** | **Cerrado** | `StockScreens.kt:158`, `NotesScreens.kt:142`, `GlobalSearchScreen.kt:50` y `RecipeScreens.kt:129` pasan de `outline` a `onSurfaceVariant` (>= 4,5:1 en los 17 temas). |
| **H268** | **Cerrado** | Alineados «Raciones» (`RecetasViewModel.kt:107`, `RecipeInput.kt:40`, `RecipeScreens.kt:157`), «Despensa» (`RecetasApp.kt:513`, `GlobalSearchScreen.kt:75`, `RecetasViewModel.kt:1132,1139,1178`), `difficultyLabel` (`GlobalSearchScreen.kt:66`, `RecipeScreens.kt:160`), color `error` en «Eliminar» de notas (`NotesScreens.kt:256`) y `paperFields()` (`ChatSheet.kt:530`, `ShoppingEditors.kt:154,162,201`, `RecipeScreens.kt:102`). La decisión de mantener el toque de oro en `ChalkDrawing` (fiel a la maqueta y al escritorio) queda bien documentada como única excepción en `DESIGN.md:118,185`. |
| **H269** | **Cerrado (con H273 Baja)** | Guarda `info.totalItemsCount > 0` (`ChatSheet.kt:320`), `remember(activeFamilyId)` en `selectedListId` (`RecetasApp.kt:759`) y guarda `SDK_INT < VANILLA_ICE_CREAM` en `BehindSystemBars` (`RecipeDetailScreen.kt:154`; ver reserva H273). |
| **H270** | **Cerrado (1–2) y bien aplazado (3)** | Punto 1: `loadRatings` limpia al cambiar de receta y valida `isActive(familyId) && ratedRecipeId == recipeId` (`RecetasViewModel.kt:1223-1236`, mutaciones `c9`–`c10`). Punto 2: `RecipeBookScreen.kt:97-102` busca `openRecipeId` en `recipes + allRecipes`. Punto 3 (filtro de despensa sin tildes ni exclusión de caducados/cero, anterior) queda bien aplazado en `HANDOFF.md:23`. |

---

## Hallazgos (ronda 2)

### H271 — Baja (introducido por este cambio): `TimerRing` fija `fontSize` sin escalar `lineHeight`, desbordando el aro en horizontal con letra grande
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/CookingScreen.kt:354-368` (en relación con `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/theme/AppTheme.kt:641,651`).
- **Escenario concreto:** En `AppTypography`, `displayLarge` declara `lineHeight = 64.sp` y `bodyMedium` declara `lineHeight = 20.sp`. En `TimerRing`, ambos `Text` dividen `fontSize` por `LocalConfiguration.current.fontScale` para no crecer fuera del aro, pero heredan el `lineHeight` original en `sp`, que sí se multiplica por `fontScale`. Con escala `2.0x`, el reloj ocupa `128 dp` de alto de línea y `"de MM:SS"` `40 dp` (`168 dp` en total) dentro de un aro horizontal de `148.dp` (~`130 dp` útiles dentro del trazo), empujando `"de MM:SS"` contra el arco inferior o recortándolo.
- **Propuesta mínima:** Aplazable a una tarea posterior. Escalar también `lineHeight` dividiendo por `LocalConfiguration.current.fontScale` (o fijar `lineHeight = TextUnit.Unspecified`) en los dos `Text` de `TimerRing`.

### H272 — Baja (introducido por este cambio): Dos restos menores de lectura repetida en `RecipeDetailScreen.kt`
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:232-238` y `487-490, 501-503`.
- **Escenario concreto:**
  1. En la cabecera del detalle (`233`), la fila de valoración media sigue usando `Modifier.semantics(mergeDescendants = true) { contentDescription = "Valoración media: $label de 5" }` envolviendo `Text(label)`, por lo que TalkBack anuncia el número dos veces (`"Valoración media: 4,5 de 5, 4,5"`).
  2. En `IngredientLine` (`489, 502`), cuando un ingrediente tiene estado `missing` (`falta`, `queda poco` o `caducado`), el texto del ingrediente ya concatena `" · ${pantry.note}"` y `stateDescription` vuelve a incluir `pantry?.note`, haciendo que el lector de pantalla repita ese estado en la misma casilla.
- **Propuesta mínima:** Aplazable a una tarea posterior. Cambiar a `clearAndSetSemantics` en la fila de valoración media (`233`) y omitir `pantry?.note` de `stateDescription` (`489`) cuando `missing` ya lo añade al texto visible.

### H273 — Baja (introducido por este cambio): La guarda `SDK_INT < 35` de `BehindSystemBars` asume `targetSdk >= 35` en Android 15
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:153-158`.
- **Escenario concreto:** Android 15 solo obliga al modo borde a borde a aplicaciones con `targetSdk >= 35`. Si el APK se compila con `targetSdk <= 34` (archivo de build fuera del paquete de esta revisión) y se ejecuta en un móvil con Android 15, la ventana arranca con `decorFitsSystemWindows = true`; al abrir una receta `BehindSystemBars` lo cambia a `false`, y al cerrarla `onDispose` omite restaurarlo a `true` por ser `SDK_INT >= 35`. El resto de la sesión quedaría en borde a borde; en pantallas de formulario sin `imePadding()` (recetas, despensa, notas) el teclado podría dejar de desplazar los botones inferiores.
- **Propuesta mínima:** Aplazable a la verificación obligatoria en Android 15 antes de publicar o subir `targetSdk`: probar en Android 15 abrir/cerrar una receta y abrir el teclado en los formularios; si `targetSdk < 35`, comprobar también `view.context.applicationInfo.targetSdkVersion < Build.VERSION_CODES.VANILLA_ICE_CREAM` (o migrar a borde a borde uniforme en toda la app).

---

## Respuesta sobre el ámbito

- **Claridad y uso con lector de pantalla y letra grande:** Los textos corregidos son naturales, coherentes con «Raciones» y «Despensa» y sin jerga técnica. La accesibilidad con lector de pantalla y la respuesta a letra grande mejoran de forma sustancial (controles de 48 dp, botón «+ Lista» separado de la casilla, mensajes y fotos del chat separados y nombrados, fichas de chat apiladas desde `1.4x`, botones de cocina auto-ajustables). Queda únicamente el ajuste menor de `lineHeight` en `TimerRing` (H271) y los dos ecos de TalkBack (H272), además de comprobar en dispositivo real `Hyphens.Auto`, TalkBack y Android 15+.
- **Alineación con `DESIGN.md`:** Verificada a nivel de código fuente y tokens (`AppTheme.kt`, `Pizarra.kt`, `PizarraPieces.kt` y pantallas cambiadas); no se han podido inspeccionar visualmente las imágenes de `capturas/` por la limitación indicada abajo.
- **Coherencia documental (`CONTINUAR.md`, `DESIGN.md`, `docs/roadmap.md`, `HANDOFF.md`):** Los cuatro documentos coinciden con lo que hace el código en `5f246b2`, distinguen con claridad lo hecho de lo aplazado y reflejan honestamente los resultados y los límites de validación.

---

## Validación

### Ejecutada en esta revisión (solo lectura)
- Revisión completa de `diff-correccion.patch` (1.811 líneas) entre `de79490` (ronda 1) y `5f246b2` (ronda 2), contrastada contra los informes de ronda 1 (`ronda1-antigravity.md`, `ronda1-codex.md`).
- Lectura íntegra en `fuentes/` de los archivos modificados y su contexto directo: `CONTINUAR.md` (tramo reciente), `DESIGN.md`, `HANDOFF.md`, `roadmap.md`, `HelpContent.kt`, `RecipeInput.kt`, `ChatSheet.kt`, `ChatScreen.kt`, `PrivateChatScreen.kt`, `ConversationsScreen.kt`, `CookingScreen.kt`, `GlobalSearchScreen.kt`, `MainSections.kt`, `MenuScreen.kt`, `NotesScreens.kt`, `PizarraPieces.kt`, `ProfileScreen.kt`, `RecetasApp.kt`, `RecetasViewModel.kt`, `RecipeBook.kt`, `RecipeBookPieces.kt`, `RecipeBookScreen.kt`, `RecipeCovers.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `RecipeKitchen.kt`, `RecipeScreens.kt`, `SharedComposables.kt`, `ShoppingEditors.kt`, `StockScreens.kt`, `WeekBoard.kt`, `AppTheme.kt`, `Pizarra.kt`, y las suites de pruebas relevantes (`RecipeDetailScreenTest.kt`, `SpokenOnceTest.kt`, `ChatSheetScreenTest.kt`, `ChatSheetTest.kt`, `FamilyChangeScreenTest.kt`, `FamilyInViewTest.kt`, `NewItemFormsRenderTest.kt`, `RecetasViewModelTest.kt`, `RecipeBookTest.kt`, `RecipeKitchenTest.kt`, `ShoppingScreenTest.kt`, `SystemBarsTest.kt`, `WeekBoardTest.kt`, `AppThemeTest.kt`).
- Cotejo de `log.txt`, `evidencia.json` (`commit: 5f246b297984db2422d656b56f6771b8d3604bc4`), `tests.txt` (recalculado sobre las 50 clases: **578 pruebas, 0 omitidas, 0 fallos, 0 errores**), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 falsos positivos conocidos en tests/docs) y `mutaciones/resultados.txt` (46/46 mutaciones detectadas entre las dos pasadas y el refuerzo de `d8`).
- Revisión estática de aislamiento entre familias/cuentas, autorización de roles y estados asíncronos (sin fugas ni escrituras cruzadas encontradas).

### No ejecutada
- **Inspección de `capturas/`:** no se pudieron leer las imágenes dentro de `capturas/` porque en modo solo lectura sin comandos no hay listado de directorios y el encargo no enumera los nombres de archivo dentro de esa carpeta.
- Sin ejecución de comandos, Gradle, pruebas unitarias, mutaciones ni escaneos de seguridad independientes (encargo en solo lectura).
- Sin verificación en teléfono físico, con TalkBack real, con diccionarios de `Hyphens.Auto`, ni en Android 15 o posterior (también sin ejecutar por el implementador, declarado en `HANDOFF.md`).
- Sin ejecución automatizada de `owasp-compliance-checker` ni comprobación del `targetSdk` en `android/app/build.gradle.kts` (fuera de la carpeta del encargo).

No se han modificado archivos, ni realizado commits, ni lanzado subagentes.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
