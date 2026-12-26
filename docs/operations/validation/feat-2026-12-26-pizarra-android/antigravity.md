Commit: 5a5f8a64a3b96e038aef15692bb8083e4205a6bf
Evidencia-SHA256: 52110bbad7c9dad1b00398876ed13c962d0d959d5a30a7c4ad4297e610eacecd
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

---

## Resumen de dictamen

**Ronda 1 de 3 sobre el rango completo (`53ca3d3..5a5f8a6`) de la sucesora `feat-2026-12-26-pizarra-android`.** Los hallazgos que llevaron a abrir esta tarea sucesora quedan cerrados: R324/H274 elimina por completo la relectura de la sesión al crear la lista y revierte la transacción si algo cambia durante la escritura; R325 retira la confirmación tardía sobre el servidor con un comportamiento comprensible para la familia; R326 cierra la búsqueda al cambiar de apartado; y H275 y H276 quedan corregidos y comprobados tanto visualmente (`menu-1.5x.png`, `reloj-girado-2x.png`) como con medición real de texto (`GraphicsMode.Mode.NATIVE`). En el rango completo, los cinco apartados conservan todas las funciones con textos claros, fidelidad a `DESIGN.md` y aislamiento consistente entre cuentas y familias.

### Qué impide aprobar vs. qué puede ir a una tarea posterior

- **Impide aprobar:** Nada (`0` Bloqueantes, `0` Altas, `0` Medias).
- **Puede ir a una tarea posterior (reservas de esta ronda):**
  - **H277 (Baja, introducido por esta tarea):** en `TodayBoard` (`RecipeBookPieces.kt:92-100, 117-146`), con letra al doble (`2x`) en teléfonos estrechos (`320–360 dp`), los rótulos laterales sin peso de `MealRow` y la fila «Gastar pronto / Ver recetas» dejan poco espacio al título del plato o aprietan el enlace «Ver recetas». Aplazable (3.1 o 9.4).
  - **H278 (Baja, anterior a esta tarea):** `ConfirmDialog` en `ChatSheet.kt:481, 489` ejecuta respuesta háptica al confirmar borrados sin comprobar `LocalHapticsEnabled.current`, ignorando el ajuste de desactivar hápticos (comportamiento heredado de los antiguos `ChatScreen.kt` y `PrivateChatScreen.kt`). Aplazable.
  - **Aplazados ya trazados:** filtro «Con lo que hay en casa» sin normalizar tildes ni excluir caducados/cantidad cero (H270.3, anterior a esta tarea), R311 y R312 en el escritorio (sprint 5), consultas sin numerar de miembros/presencia/estadísticas/ranking y residuos declarados (3.1, 3.2, 5, 6.1 y 6.2).
  - **Pendiente antes de publicar versión (no bloquea fusionar en `main`, pues no despliega ni saca versión):** comprobación en teléfono físico, navegación y locución real con TalkBack, `Hyphens.Auto` con diccionarios de español del dispositivo y comportamiento de `BehindSystemBars` y teclado en Android 15 o posterior.

---

## Dictamen sobre H274 a H276, R325 y R326

| ID | Estado | Verificación en `5a5f8a6` |
|---|---|---|
| **H274 / R324** | **Cerrado** | `ShoppingListRepository.addToListOrNew` (`Repositories.kt:1667-1676`) recibe `familyId` explícitamente desde `RecetasViewModel.addMissingToShopping` (`RecetasViewModel.kt:977`) y delega en `insertList(familyId, newListName)` e `insertItem(familyId, target, ...)` sin volver a leer `sessionStore`. `allowed()` (familia activa, cuenta y rol `OWNER`/`ADMIN`) se comprueba al entrar en `transactor.run` y de nuevo con `check(allowed())` antes de confirmar: si cambia cualquier condición durante la escritura, se deshace la transacción completa y `say()` calla si cambió la familia o la cuenta (o avisa con `FORBIDDEN_SHOPPING` si solo se perdió el permiso). `createList` y `addItem` comparten ambas funciones privadas sin cambiar su comportamiento. Cubierto con Room en memoria en `ConcurrentEditSyncTest.kt:762-778` (comprobando filas pendientes en ambas familias) y mutaciones `g1`–`g3`. |
| **R325** | **Cerrado y comprensible** | Desaparecen `openedUntold` y `toldAt` (`RecetasViewModel.kt:1410-1457`). `markSectionSeen` solo apaga el aviso local y llama al servidor si la sección ya tenía el aviso a la vista; `stopChatBadge()` limpia `activityChangedAt`. **Valoración de UX:** la consecuencia aceptada —si alguien entra a un apartado justo antes de llegar la respuesta inicial de novedades, el punto dorado se enciende después y se apaga al volver a entrar— se entiende con naturalidad y es claramente preferible a dar por vista en el servidor una nota o receta posterior que la persona no ha visto (el fallo de R325), eliminando también R322. Si el aviso sí estaba visible al pulsar, una respuesta atrasada no lo vuelve a encender (`RecetasViewModelTest.kt:303-344`, mutaciones `a4` y `g4`). |
| **R326** | **Cerrado** | `RecetasApp.kt:599-603` limpia `searchActive = false` y `searchQuery = ""` al pulsar cualquier apartado de la barra inferior, de forma que la búsqueda global deja de tapar el apartado elegido y no se confirma su lectura sin verlo. Cubierto en `FamilyChangeScreenTest.kt:330-343` y mutación `g5`. |
| **H275** | **Cerrado** | `MenuScreen.kt:216` reduce el margen derecho de las filas desplegadas de desayuno y merienda de `54.dp` a `8.dp`, manteniendo `54.dp` solo en la cabecera `Comida / Cena` (`126`). Confirmado visualmente en `capturas/menu-1.5x.png`: «Desayuno  Tostadas» ahora cabe entera en una sola línea dentro del marco dorado. |
| **H276** | **Cerrado** | `CookingScreen.kt:376-403` aplica `Modifier.weight(1f, fill = false)` a ambos `ChalkButton` y extrae `ButtonWord` con `TextAutoSize.StepBased(5.sp, style.fontSize, 0.5.sp)` tanto para «1 min» como para «Empezar» / «Pausa» / «Seguir» / «Otra vez». `SpokenOnceTest.kt:43` activa `@GraphicsMode(GraphicsMode.Mode.NATIVE)` (corrigiendo la medida irreal de 1 px por carácter) y añade `conLetraGrandeYElTelefonoGiradoElBotonDelRelojSeLeeEntero` (`231.dp`, `2x`, «Empezar» y «Otra vez»), cubierto por mutaciones `g6`–`g7` y verificado visualmente en `capturas/reloj-girado-2x.png`. |

---

## Hallazgos (rango completo)

### H277 — Baja (introducido por esta tarea, aplazable): En `TodayBoard`, con letra al doble en teléfonos estrechos, los rótulos laterales dejan poco sitio al título y a «Ver recetas»
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeBookPieces.kt:92-100, 117-146`.
- **Escenario concreto:**
  1. En `MealRow` (`117-146`), `meal.label` (`labelLarge`, sin `weight`) y `meal.time` (`bodyMedium`, sin `weight`) se miden antes que `Box(Modifier.weight(1f))` para `meal.title` (`19.sp`, `maxLines = 2`). Con `fontScale = 2f` en un móvil compacto (`320–360 dp`, ancho útil interior de `240–280 dp`), «Desayuno» o «Merienda» (~125 dp) más «1 h 10» o «45 min» (~85 dp) dejan solo entre ~20 y 70 dp al título a `38 dp` de tamaño, truncándolo a unas pocas letras con puntos suspensivos.
  2. En la cabecera de «Gastar pronto» (`92-100`), `Text("Gastar pronto")` y `Row { Text("Ver recetas"); Icon }` van ambos sin `weight` en la misma fila; a `2x` superan juntos ~350 dp, comprimiendo y partiendo «Ver recetas» incluso en `411 dp`.
  3. No existe captura ni prueba de `TodayBoard` a `2x` en `capturas/` o `SpokenOnceTest.kt`.
- **Propuesta mínima:** Aplazable (sprint 3.1 o 9.4). Cuando `LocalDensity.current.fontScale >= 1.4f` (mismo umbral ya usado en `MainSections.kt:85`), apilar `meal.label` y `meal.time` encima del título en `MealRow` y colocar «Ver recetas» en una línea aparte (o `FlowRow`), cubriéndolo en `SpokenOnceTest`.

### H278 — Baja (anterior a esta tarea, aplazable): El diálogo de confirmación del chat vibra aunque los hápticos estén desactivados
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatSheet.kt:480-498` (heredado de los antiguos `ChatScreen.kt` y `PrivateChatScreen.kt`).
- **Escenario concreto:** Una persona desactiva los hápticos en Perfil → «Tema, sonido y hápticos» (`HelpContent.kt:100` indica que «se pueden desactivar»). Al confirmar «Borrar chat para mí» o «Eliminar mensaje» en el chat familiar o en un chat privado, `ConfirmDialog` llama a `haptics.performHapticFeedback(HapticFeedbackType.LongPress)` (`489`) sin comprobar `LocalHapticsEnabled.current`, a diferencia del resto de confirmaciones de borrado (`NotesScreens.kt:198`, `StockScreens.kt:211`, `RecetasApp.kt:832, 855`, `ProfileScreen.kt:140, 211`).
- **Propuesta mínima:** Aplazable. Comprobar `if (LocalHapticsEnabled.current)` antes de invocar `performHapticFeedback` en `ChatSheet.kt:489`.

---

## Dictamen sobre el rango completo

### 1. Navegación con cinco apartados y claridad de textos
- **La familia encuentra todo con cinco apartados (`Recetas`, `Planificar`, `Despensa`, `Familia`, `Perfil`):**
  - *Recetas* reúne la pizarra «Hoy» (tocar un hueco lleva a Planificar; tocar un plato abre su receta aunque esté activo el filtro de despensa; «Gastar pronto → Ver recetas» activa el filtro de casa), búsqueda en títulos/descripciones/ingredientes sin tildes, etiquetas de filtro combinables, ordenación, detalle con raciones/despensa/`+ Lista`/valoraciones y modo cocina.
  - *Planificar* agrupa *Menú* y *Compra* mediante un selector partido que conserva la elección (`rememberSaveable`), con semana en pizarra y listas de la compra en fichas de papel.
  - *Despensa* mantiene búsqueda, filtros («Lo que caduca antes», «Queda poco»), caducidades en palabras, detalle y formulario.
  - *Familia* sitúa *Chat familiar* y *Chat privado* arriba con sus contadores de mensajes nuevos y *Notas* debajo; si no hay chats privados, `ConversationsScreen` explica de forma directa cómo iniciar uno desde Perfil → Miembros.
  - *Perfil* reúne datos personales, cambio y creación de familia, estadísticas («En casa»), ranking, Miembros (con presencia y acceso directo a mensaje privado), Ajustes (Tema/sonido/hápticos, Centro de ayuda, Buscar actualizaciones y Servidor plegable), Cuenta y Cerrar sesión. «Buscar en todo» y «Actualizar» están en la barra superior de los cinco apartados; «Salir de la aplicación» desaparece de forma lógica en Android.
- **Textos y ayuda:** Lenguaje natural, claro y sin jerga («1½ l», «¼ kg», «Caduca mañana», «Queda 1 por comprar», «Gastar pronto»). Cada referencia de `HelpContent.kt` coincide con el rótulo real en pantalla (cinco apartados, corazón de favoritas, etiquetas, `+ Lista`, añadir otro plato en el menú, Ajustes en Perfil).

### 2. Fidelidad a `DESIGN.md` e inspección de `capturas/`
Todas las pantallas migradas usan la paleta y tipografía de `DESIGN.md` (`Pizarra.kt`, `AppTheme.kt`, `PizarraPieces.kt`, `RecipeBookPieces.kt`), respetan la regla del oro (incluida la excepción documentada del toque en los dibujos de tiza) y mantienen contrastes >= 4,5:1 en los diecisiete temas (`AppThemeTest.kt`). Inspección directa de las 11 capturas de `capturas/`:
- `menu.png` y `menu-1.5x.png`: pizarra semanal enmarcada en roble, día actual recuadrado a pulso en oro, huecos discontinuos y jerarquía fieles a `DESIGN.md`; en `menu-1.5x.png`, «Desayuno  Tostadas» se lee ahora en una sola línea sin desperdiciar margen derecho (H275 cerrado).
- `ingredientes.png`, `ingredientes-2x.png` e `ingredientes-noche.png`: contraste claro y oscuro muy bueno, círculos continuos/discontinuos, fracciones (`¼ l`), `+ Lista` / `En la lista` y tachado de tiza fieles a `DESIGN.md`, sin recortes a `2x`.
- `familia.png` y `familia-2x.png`: fichas de papel (`paperCard`) sobre estraza, insignias doradas con texto en tinta y apilado vertical limpio a `2x` (`fontScale >= 1.4f`).
- `cocina-2x.png`: «Anterior» y «Siguiente» encogen en una línea sin cortes ni desbordes a `2x`. *(Nota del arnés de captura, no de la app: la flecha `←` sale oscura porque la captura aislada no envuelve `CookButtons` en `LocalContentColor provides board.chalk`, que `CookingScreen.kt:207` sí provee.)*
- `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`: aro dorado con desgaste de tiza sobre las cifras alineadas (`tnum, lnum`), mismo tamaño y centrado del reloj en `1x` y `2x`, y en `reloj-girado-2x.png` (`231.dp`, `2x`) los botones «+ 1 min» y «Empezar» caben completos en una sola línea sin cortarse (H276 cerrado).

### 3. Lector de pantalla, letra grande, claro y oscuro
- **Lector de pantalla:** Controles bien resueltos en todo el rango: locución sin duplicaciones en `AddButton`, `UnreadBadge`, `MyAvatar`, `RecipeDetail` (valoración media con `clearAndSetSemantics`, `+ Lista` separado de la casilla `Role.Checkbox` y cantidad en `stateDescription` sin repetir el estado de despensa), `ChatSheet` (autor oculto a accesibilidad para no duplicar la frase única del mensaje y fotos con acción independiente), `MenuScreen` (huecos y platos con día y comida, zonas táctiles >= 48 dp), `ProfileScreen` (presencia con forma rellena/hueca + descripción) y encabezados `heading()`. Pendiente probar TalkBack en teléfono físico.
- **Letra grande:** La mayoría de pantallas responden bien sin cajas de alto fijo ni recortes (`SpokenOnceTest` en modo nativo + capturas `1.5x`/`2x`; barra inferior limitada a `1.15x` para no truncar los cinco rótulos). Queda el ajuste menor de `TodayBoard` a `2x` (H277). En `menu-1.5x.png` e `ingredientes-2x.png` faltan guiones de separación porque Robolectric no incluye diccionarios de español; `Hyphens.Auto` sigue pendiente de comprobar en teléfono real.
- **Claro y oscuro:** Bien diferenciados en papel/kraft y pizarra nocturna (`ingredientes-noche.png`, bordes en mensajes propios y en `Face` de noche, barras del sistema ajustadas con `BoardSystemBar` y `BehindSystemBars`). Pendiente probar `BehindSystemBars` y teclado en Android 15+.

### 4. Aislamiento entre cuentas y familias
No se ha encontrado en el rango de esta tarea ningún camino que muestre, escriba o anuncie datos de otra cuenta o familia:
- Al cambiar `activeFamilyId` se cierran receta, modo cocina, nota, producto, lista abierta, diálogos de borrar/renombrar, hoja del menú y chats (`remember(activeFamilyId)` / `key(activeFamilyId)`). Durante la animación de salida de `RecipeDetail`, `here = recipe.familyId == activeFamilyId` aplica `Modifier.unattended()` y cierra `RecipeMenu`.
- `household` etiqueta la familia de despensa y lista abierta y `RecipeDetail` descarta cualquier emisión de otra familia.
- `addMissingToShopping` y `addToListOrNew` escriben siempre en la familia de la receta, revalidan familia, cuenta y rol dentro de la transacción antes y después de escribir, y envían sus avisos por `familyMessage` cancelado al cambiar de familia.
- `loadRatings` y `submitRating` validan familia, cuenta y receta abierta.
- Los avisos de chats privados distinguen conversaciones propias, ajenas y sin resolver sin contar mientras se consulta, ordenan respuestas (`request > conversationsShown`), comprueban familia y cuenta y se vacían en `stopChatBadge()`.
- Los avisos de novedades de sección comprueban familia, cuenta y orden, y no confirman al servidor sin aviso a la vista.
- Los formularios conservan su borrador porque fijan `FormOwner` al abrirse.

### 5. Coherencia documental (`CONTINUAR.md`, `DESIGN.md`, `docs/roadmap.md`, `HANDOFF.md`)
Los cuatro documentos coinciden con el código de `5a5f8a6`:
- `CONTINUAR.md:7579-7590` describe fielmente los cinco apartados, las pantallas migradas, las correcciones de `ChatSheet`, `+ Lista`, avisos de novedades (R325), cierre de búsqueda (R326), reloj de cocinar, ayuda y lo pendiente, dejando claro que no saca versión.
- `DESIGN.md` coincide en paleta, tipografía, regla del oro con su excepción, `chalkWriting()` al 47 %, tachado de 240 ms y componentes de Android.
- `docs/roadmap.md:44-50` refleja exactamente lo cubierto (`8.0b` a `9.3` y perfil), lo pendiente para `9.4` (entrada, ayuda, bienvenida, selector de tema, búsqueda global), la ubicación de Miembros en Perfil y el nivel H.
- `HANDOFF.md` concuerda con el historial (`log.txt`), los resultados reales (`594` pruebas, `64/64` mutaciones, escaneo sin bloqueantes), el alcance de las correcciones de la sucesora, los aplazados y las pruebas físicas no ejecutadas.

---

## Validación

### Ejecutada en esta revisión (solo lectura)
- Lectura de `encargo-antigravity.md`, `diff-correccion.patch` (541 líneas), `ronda3-codex.md`, `ronda3-antigravity.md`, extractos relevantes de `diff-tarea.patch` (rango completo `53ca3d3..5a5f8a6`) y lectura íntegra de todos los archivos fuente de producción, documentación y pruebas en `fuentes/`: `CONTINUAR.md`, `DESIGN.md`, `roadmap.md`, `HANDOFF.md`, `HelpContent.kt`, `RecipeInput.kt`, `Repositories.kt` (`ShoppingListRepository`), `AppTheme.kt`, `Pizarra.kt`, `PizarraPieces.kt`, `MainSections.kt`, `RecetasApp.kt`, `RecetasViewModel.kt`, `RecipeBook.kt`, `RecipeBookPieces.kt`, `RecipeBookScreen.kt`, `RecipeCovers.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `RecipeKitchen.kt`, `RecipeScreens.kt`, `CookingScreen.kt`, `MenuScreen.kt`, `WeekBoard.kt`, `NotesScreens.kt`, `StockScreens.kt`, `ShoppingEditors.kt`, `ProfileScreen.kt`, `GlobalSearchScreen.kt`, `ChatSheet.kt`, `ChatScreen.kt`, `ConversationsScreen.kt`, `PrivateChatScreen.kt`, `SharedComposables.kt`, y las pruebas `ConcurrentEditSyncTest.kt`, `FamilyChangeScreenTest.kt`, `FamilyInViewTest.kt`, `RecetasViewModelTest.kt`, `RecipeDetailScreenTest.kt`, `SpokenOnceTest.kt`, `ChatSheetScreenTest.kt`, `ChatSheetTest.kt`, `RecipeBookTest.kt`, `RecipeKitchenTest.kt`, `WeekBoardTest.kt`, `ShoppingScreenTest.kt`, `NewItemFormsRenderTest.kt`, `SystemBarsTest.kt` y `AppThemeTest.kt`.
- Inspección visual directa de las 11 imágenes de `capturas/`: `menu.png`, `menu-1.5x.png`, `ingredientes.png`, `ingredientes-2x.png`, `ingredientes-noche.png`, `familia.png`, `familia-2x.png`, `cocina-2x.png`, `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`.
- Comprobación de `log.txt`, `evidencia.json` (`commit: 5a5f8a64a3b96e038aef15692bb8083e4205a6bf`, `base_commit: 53ca3d38ce47b29bc0dfa81e16266009eaad34ab`, `supersedes: ["feat-2026-12-25-pizarra-android"]`, 48 `owned_paths`, perfil `android` con `exit_code: 0`), recálculo manual de las 50 clases de `tests.txt` (**594 pruebas, 0 omitidas, 0 fallos, 0 errores**), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI de ejemplo no verificadas, 0 bloqueantes) y `mutaciones/errores.mjs` + `mutaciones/resultados.txt` (**64 de 64** mutaciones detectadas, incluyendo `a4` tras la prueba de `5a5f8a6` y `g1`–`g7`).
- Revisión estática de aislamiento entre cuentas/familias, permisos y concurrencia en todas las rutas del rango.

### No ejecutada
- Sin ejecución de comandos, Gradle, compilación, pruebas unitarias, mutaciones ni escaneos independientes (encargo en solo lectura sin comandos).
- Sin cálculo directo de la huella SHA-256 de `evidencia.json` ni verificación directa de `android/app/build.gradle.kts` fuera de la carpeta autorizada.
- Sin prueba en teléfono físico, con TalkBack, con diccionarios reales de `Hyphens.Auto` ni en Android 15 o posterior (también sin ejecutar por el implementador, declarado en `HANDOFF.md` y `CONTINUAR.md`).
- Sin ejecución automatizada de `owasp-compliance-checker` (no disponible en esta sesión).

No se han modificado archivos, realizado commits ni lanzado subagentes.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
