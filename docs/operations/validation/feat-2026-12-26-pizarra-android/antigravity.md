Commit: 7bd4a326fb9ae66cbe411d5fffb411f59be8916d
Evidencia-SHA256: 3d8e0ea7cd1fda3a815b4aac0aeaf7ff7db1a527eb5e0f90a8fb0e0fccf080d9
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

---

## Resumen de dictamen

**Ronda 3 de 3 sobre el rango completo (`53ca3d3..7bd4a32`) de `feat-2026-12-26-pizarra-android`.** Las correcciones de esta ronda cierran el bloqueo **R330** y los cuatro aplazables **R331–R334** de Codex, refuerzan la cobertura de cambio de cuenta/familia en chats privados y perfil, y corrigen las tres observaciones menores de la ronda 2 (`CONTINUAR.md`, `docs/roadmap.md` y la separación en «Gastar pronto»). Solo aparece un detalle cosmético menor (**H279**, Baja, en el modo cocina para recetas sin pasos) que no impide aprobar.

### Qué impide aprobar vs. qué puede ir a una tarea posterior

- **Impide aprobar:** Nada (`0` Bloqueantes, `0` Altas, `0` Medias).
- **Puede ir a una tarea posterior (no bloquea fusionar en `main`, que no despliega servidor ni saca versión):**
  - **H279 (Baja, expuesto por la corrección de R334 en esta ronda):** en una receta sin pasos que se abre en modo cocina, durante los 3 primeros segundos aparece abajo la pista de deslizar/usar volumen para cambiar de paso aunque arriba dice «Esta receta aún no tiene pasos». Puede ir al sprint 3.1 junto a modo cocina.
  - **R329 (Media, introducido por la nueva pestaña Planificar):** pasar de Compra a Menú y volver descarta la lista abierta y el texto escrito en «Añadir producto». Aplazado al sprint 3.2 y trazado en `HANDOFF.md` y `CONTINUAR.md`.
  - **Aplazados anteriores a esta tarea:** filtro «Con lo que hay en casa» sin normalizar tildes ni descartar caducados o cantidad cero (H270.3), R311 y R312 en escritorio (sprint 5), consultas sin numerar de miembros/presencia/estadísticas/ranking y residuos declarados (3.1, 3.2, 5, 6.1 y 6.2).
  - **Validación física obligatoria antes de publicar versión:** teléfono real, navegación y locución real con TalkBack, `Hyphens.Auto` con diccionarios de español del dispositivo y comportamiento de `BehindSystemBars`, diálogos con campo de texto y teclado en Android 15 o posterior.

---

## 1. Dictamen sobre las correcciones de la ronda 3 (`70443cc..7bd4a32`)

| Punto | Estado | Comprobación en `7bd4a32` y riesgo de regresiones |
|---|---|---|
| **R330** (chats privados) | **Cerrado, sin regresiones de seguridad ni de destinatario** | `RecetasViewModel.kt:1551-1567, 1579, 1791` numera las aperturas con `chatVisit` (sube al pedir conversación, al abrir cualquier privado y al abrir el chat familiar) y descarta respuestas anteriores antes de abrir o avisar errores. `ConversationsScreen.kt:64-70` envuelve `PrivateChatScreen` en `key(current.conversationId)`, destruyendo borrador, diálogos (`confirmClear`, `editing`, `deleting`, `viewing`) y `imagePicker` al cambiar de interlocutor. `PrivateChatScreen.kt:20, 47-56` y `RecetasViewModel.kt:1650-1695, 1733-1748` vinculan envío de texto, envío de foto y vaciado al `conversationId` donde se decidieron (`privateChatIn(conversationId)`). `RecetasApp.kt:712` comprueba `tab == MainTab.PROFILE` antes de abrir el chat solicitado desde Miembros. Cubierto por `FamilyInViewTest.kt:342-398`, `FamilyChangeScreenTest.kt:425-465` y mutaciones `i1`–`i6`. *(Matiz menor no bloqueante: si se pide un chat en Perfil, se va a otro apartado y se vuelve a Perfil sin abrir ningún chat antes de que llegue la respuesta lenta —o si se abre la búsqueda global o Ajustes en Perfil—, la respuesta podría abrir esa conversación sobre Perfil; nunca sobre otro chat ni arrastrando estados ajenos.)* |
| **R331** (edición tardía en chat) | **Cerrado, sin regresiones** | `ChatSheet.kt:278, 291` guarda `row.line.copy()` al abrir `EditDialog` y compara identidad de instancia (`editing === line`) en el callback de guardado. Así una respuesta tardía no cierra ni la edición de otro mensaje ni una segunda edición del mismo mensaje. Cubierto en `ChatSheetScreenTest.kt:155-178` y mutaciones `i7`–`i8`. *(Queda anotado el límite de Robolectric a `411 dp` con diálogos de texto y que no se prueba en un teléfono real.)* |
| **R332** (cantidades mínimas en «+ Lista») | **Cerrado, coherente con la experiencia familiar** | `RecetasViewModel.kt:976` eleva a `0.001` (el mínimo positivo de `DECIMAL(10,3)` en el servidor y de `RecipeInput.kt:58`) cualquier cantidad positiva que al redondear a tres decimales quedaría en `0.0`, evitando apuntar «0 kg». En la lista de la compra se muestra como `<0,01 kg` (`RecetasApp.kt:985` vía `quantityLabel`), en el editor aparece `0.001` (`ShoppingEditors.kt:132`) y al compartir se incluye `0.001 kg` (`RecetasApp.kt:943`). Para la familia resulta más útil redondear al mínimo positivo representable que rechazar el toque al escalar raciones. Cubierto en `RecetasViewModelTest.kt:894-908` y mutación `i9`. |
| **R333** (100 raciones) | **Cerrado, sin regresiones** | `RecipeDetailScreen.kt:400` amplía el rango del selector de `1..99` a `1..100`, alineado con `RecipeInput.kt:40`. Cubierto en `RecipeDetailScreenTest.kt:188-198` y mutación `i10`. |
| **R334** («Cocinar» sin pasos) | **Cerrado, con un detalle cosmético menor (H279)** | `RecipeDetailScreen.kt:302` muestra «Cocinar» cuando `steps.isNotEmpty() || ingredients.isNotEmpty()`. En `CookingScreen.kt`, una receta solo con ingredientes mantiene la pantalla encendida, ofrece el botón «Ingredientes» con las mismas raciones y tachado, oculta `StepTally`, muestra «Esta receta aún no tiene pasos» y cambia el botón principal a «Cerrar». Cubierto en `RecipeDetailScreenTest.kt:200-205` y mutación `i11`. Abre únicamente **H279** (Baja). |
| **Pruebas y observaciones de ronda 2** | **Cerradas** | `RecetasViewModelTest.kt:85, 506` usa getter dinámico para `familyId` y cambia realmente a `FAMILY_B`; `RecetasViewModelTest.kt:514-531` (`7bd4a32`) añade la regresión para otra persona en la misma familia (cazando `a10`); `FamilyChangeScreenTest.kt:367, 378, 396` verifica también la cifra de recetas en Perfil (cazando `i12`); `RecipeBookPieces.kt:103` añade `padding(start = 8.dp)` en la caducidad de «Gastar pronto» (verificado visualmente en `capturas/hoy-2x.png`); `CONTINUAR.md:7592` corrige el «y» repetido y `docs/roadmap.md:24` refleja que el formulario de notas ya se desplaza. *(Detalle trivial en archivo de pruebas, sin hallazgo: `FamilyChangeScreenTest.kt:16, 18` duplica el import `hasSetTextAction`.)* |

---

## 2. Hallazgos (numerados desde H279)

### H279 — Baja — En modo cocina de una receta sin pasos, la pista inicial indica cambiar de paso

**Introducido/expuesto por esta ronda (corrección de R334). No impide aprobar; aplazable al sprint 3.1.**

- **Archivo y línea:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/CookingScreen.kt:165-167, 228, 430-441` (en relación con `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:302`).
- **Escenario concreto:** Una persona abre una receta que tiene ingredientes pero aún no tiene pasos y pulsa «Cocinar» (habilitado en esta ronda). En orientación vertical, el centro de la pizarra muestra «Esta receta aún no tiene pasos», pero al mismo tiempo, durante los 3 primeros segundos (`showHint == true`), la franja inferior muestra «Desliza o usa las teclas de volumen para cambiar de paso» (`NextStep("")`), aunque deslizar y las teclas de volumen no hacen nada porque `go()` retorna al instante cuando `steps.isEmpty()` (`CookingScreen.kt:144`).
- **Propuesta mínima:** En `CookingScreen.kt:166`, condicionar la pista inicial a que existan pasos: `if (showHint && steps.isNotEmpty()) "" else steps.getOrNull(index + 1)?.instruction`.

---

## 3. Dictamen sobre el rango completo (`53ca3d3..7bd4a32`)

### 3.1. Navegación con cinco apartados y claridad de textos
- **Cinco apartados (`Recetas`, `Planificar`, `Despensa`, `Familia`, `Perfil`):** toda la funcionalidad anterior sigue accesible y bien ubicada. *Recetas* agrupa la pizarra «Hoy» (tocar un hueco abre Planificar; tocar un plato abre su receta aunque el filtro de despensa la oculte; «Gastar pronto → Ver recetas» activa el filtro de casa), buscador sin tildes en título/descripción/ingredientes, filtros combinables, ordenación, detalle con raciones/despensa/`+ Lista`/valoraciones y modo cocina (ahora también con solo ingredientes). *Planificar* reúne *Menú* y *Compra* con selector partido persistente (`rememberSaveable`). *Despensa* conserva búsqueda, filtros («Lo que caduca antes», «Queda poco»), caducidades en palabras, detalle y formulario. *Familia* reúne *Chat familiar* y *Chat privado* con sus contadores arriba y *Notas* debajo, guiando en `ConversationsScreen` hacia Perfil → Miembros para abrir el primer privado. *Perfil* mantiene datos de cuenta, cambio y creación de familia, «En casa», ranking, Miembros (con presencia y acceso a privado), Ajustes (Tema/sonido/hápticos, Centro de ayuda, Buscar actualizaciones y Servidor plegable), Cuenta y Cerrar sesión. «Buscar en todo» y «Actualizar» están en los cinco apartados; «Salir de la aplicación» se retira de forma coherente en Android.
- **Textos y ayuda:** claros, naturales y sin tecnicismos («1½ l», «¼ kg», «<0,01 kg», «Caduca mañana», «Queda 1 por comprar», «Gastar pronto»). `HelpContent.kt` refleja fielmente los cinco apartados, los rótulos reales y el comportamiento del menú (añadir otro plato a la misma comida).

### 3.2. Fidelidad a `DESIGN.md` e inspección de `capturas/`
Todas las pantallas del rango siguen la paleta, tipografía (Vollkorn con `lnum` y Libre Franklin), regla del oro (incluida la excepción documentada del toque en los dibujos de tiza), desgaste de tiza (`chalkWriting()` conserva `120/255 ≈ 47 %`) y contrastes `>= 4,5:1` en los 17 temas (`AppThemeTest.kt`). Inspección directa de las 13 imágenes actuales en `capturas/`:
- `hoy.png` y `hoy-2x.png`: pizarra «Hoy» enmarcada en roble, comida actual en oro con subrayado a pulso, huecos discontinuos, «Gastar pronto» y «Ver recetas >» legibles sin recortes en 1x y 2x; en `hoy-2x.png`, «Espinacas frescas» y «hoy» quedan ahora claramente separados (`8.dp`).
- `menu.png` y `menu-1.5x.png`: pizarra semanal fiel a `DESIGN.md`, hoy recuadrado a pulso en oro y «Desayuno  Tostadas» en una línea a 1,5x.
- `ingredientes.png`, `ingredientes-2x.png` e `ingredientes-noche.png`: contraste claro y oscuro nítido, círculos continuos/discontinuos, fracciones (`¼ l`), `+ Lista` / `En la lista` y tachado de tiza sin recortes a 2x.
- `familia.png` y `familia-2x.png`: fichas de papel con canto sobre estraza, insignias doradas con tinta y apilado vertical a ancho completo a 2x (`fontScale >= 1.4f`).
- `cocina-2x.png`: «Anterior» y «Siguiente» ajustan tamaño en una línea sin cortes a 2x. *(La flecha oscura del arnés aislado no ocurre en la app, donde `CookingScreen.kt:207` provee `LocalContentColor provides board.chalk`.)*
- `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`: aro dorado con desgaste de tiza y cifras alineadas (`tnum, lnum`) al mismo tamaño y centradas en 1x y 2x, y botones `+ 1 min` y `Empezar` en una sola línea incluso girado (`231 dp`, `2x`).

### 3.3. Lector de pantalla, letra grande, claro y oscuro
- **Lector de pantalla:** semántica limpia sin duplicaciones ni botones atrapados en casillas (`AddButton`, `UnreadBadge`, `MyAvatar`, valoración media en `RecipeDetail`, `+ Lista` fuera de `Role.Checkbox` con cantidad en `stateDescription`, `ChatSheet` con autor oculto a accesibilidad y fotos tocables aparte, `MenuScreen` con día/comida y zonas táctiles `>= 48 dp`, `ProfileScreen` con presencia por forma y texto, y encabezados `heading()`). Pendiente comprobar con TalkBack real.
- **Letra grande:** `TodayBoard`, `NoteForm`, `FamilyScreen`, `CookingScreen`, `MenuScreen` e `IngredientLine` se adaptan sin cajas de alto fijo ni recortes (`SpokenOnceTest` y `FamilyChangeScreenTest` en modo nativo; barra inferior acotada a `1,15x` para conservar los cinco rótulos). `Hyphens.Auto` sigue pendiente de comprobar en un teléfono real con diccionarios de español.
- **Claro y oscuro:** contraste y separación bien resueltos en ambos modos (bordes nocturnos en mensajes propios y en `Face`, barras del sistema coordinadas con `BoardSystemBar` y `BehindSystemBars`). Pendiente comprobar en Android 15 o posterior.

### 3.4. Aislamiento entre cuentas y familias
No queda en el rango revisado ningún camino por el que se muestren, modifiquen o cuenten datos de otra cuenta o familia:
- **Listas locales al cambiar de familia:** `activeFamilyId` expone directamente `sessionStore.familyIdFlow`, y `collectOf` filtra por familia activa todas las listas Room en `RecetasApp`, `RecipeBookScreen` y `ProfileScreen`. Al cambiar de familia se cierran al instante chats, receta abierta y modo cocina (`key(activeFamilyId)` sin animación de salida), nota, producto, hoja del menú, lista abierta y diálogos de borrado/renombrado/gestión de miembros.
- **Detalle y «+ Lista»:** `household` etiqueta su familia; `addMissingToShopping` y `addToListOrNew` actúan sobre `recipe.familyId`, revalidan familia, cuenta y rol dentro de la transacción (deshaciendo si cambian) y emiten avisos por `familyMessage` cancelado al cambiar de familia.
- **Chats privados, avisos y cambio de cuenta:** `createOrGetConversation` valida familia, cuenta y `chatVisit`; `ConversationsScreen` aísla cada conversación con `key(current.conversationId)`; enviar texto, enviar imagen y vaciar exigen coincidencia con la conversación activa (`privateChatIn`). `leaveFamily()` y `sessionEnded()` limpian de forma síncrona el estado familiar y los contadores de privados (`unreadOfAll`, conjuntos de clasificación y bandeja), cubierto ahora también para cambio de cuenta dentro de la misma familia (`RecetasViewModelTest.kt:514-531`). `markSectionSeen` no envía confirmaciones tardías y cambiar de apartado cierra la búsqueda global.
- **Residuos conocidos fuera del alcance de esta ronda:** consultas sin numerar de miembros/presencia/estadísticas/ranking (preexistentes y declaradas aplazadas) y `filteredRecipes` si `_filterByStock` está activo un instante al cambiar de familia (nunca muestra filas de A, ya que `collectOf` las filtra).

### 3.5. Coherencia documental (`CONTINUAR.md`, `DESIGN.md`, `docs/roadmap.md`, `HANDOFF.md`)
Los cuatro documentos coinciden con el código en `7bd4a32`:
- `CONTINUAR.md:7579-7593` describe fielmente los cinco apartados, las pantallas Pizarra, los arreglos de chats privados, edición tardía, cantidades mínimas, 100 raciones, «Cocinar» sin pasos, la corrección de la ayuda y los pendientes (3.1, 3.2, 5 y nota media), sin erratas y aclarando que no saca versión.
- `DESIGN.md` concuerda con tokens, tipografía, regla del oro y su excepción, desgaste de tiza, `paperCard`, etiquetas, tachado de 240 ms y componentes de Android.
- `docs/roadmap.md:24, 44-50` refleja correctamente que `NoteForm` ya se desplaza (quedando pendiente `StockForm` en 3.2), lo cubierto de 8.0b a 9.3 y perfil, lo pendiente de 9.4, la ubicación de Miembros en Perfil y el nivel H.
- `HANDOFF.md` concuerda con `log.txt`, `evidencia.json`, `tests.txt` (606 pruebas), `scan.txt`, `mutaciones/resultados.txt` (85/85), las correcciones de las rondas 1 y 2, el límite de Robolectric a `411 dp`, los aplazamientos y las validaciones físicas pendientes.

---

## 4. Validación

### Ejecutada en esta revisión (solo lectura)
- Lectura de `encargo-antigravity.md`, `diff-correccion.patch` (660 líneas), `ronda2-codex.md`, `ronda2-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt`, `mutaciones/errores.mjs` y `mutaciones/resultados.txt` dentro de `C:/tmp/w7/.superpowers/revision-63s3/` (y, antes de leer la restricción de ruta del encargo, lectura inicial de `docs/operations/modelos-multiagente.md`, `.agents/review-ledger.yaml`, `HANDOFF.md` y `docs/operations/piloto-gobernanza.md`).
- Lectura de los archivos completos en `fuentes/`: `CONTINUAR.md` (entrada vigente), `DESIGN.md`, `roadmap.md`, `HANDOFF.md`, `HelpContent.kt`, `ChatSheet.kt`, `ConversationsScreen.kt`, `PrivateChatScreen.kt`, `ChatScreen.kt`, `RecetasApp.kt`, `RecetasViewModel.kt`, `RecipeDetailScreen.kt`, `RecipeKitchen.kt`, `CookingScreen.kt`, `RecipeBookPieces.kt`, `RecipeBookScreen.kt`, `RecipeBook.kt`, `RecipeCovers.kt`, `RecipeFormScreen.kt`, `RecipeScreens.kt`, `RecipeInput.kt`, `ProfileScreen.kt`, `MainSections.kt`, `MenuScreen.kt`, `WeekBoard.kt`, `NotesScreens.kt`, `StockScreens.kt`, `ShoppingEditors.kt`, `GlobalSearchScreen.kt`, `SharedComposables.kt`, `PizarraPieces.kt`, `Pizarra.kt`, `AppTheme.kt`, `Repositories.kt`, y las pruebas `ChatSheetScreenTest.kt`, `ChatSheetTest.kt`, `FamilyChangeScreenTest.kt`, `FamilyInViewTest.kt` (tramo relevante), `RecetasViewModelTest.kt` (tramos relevantes), `RecipeDetailScreenTest.kt`, `RecipeBookTest.kt`, `RecipeKitchenTest.kt`, `WeekBoardTest.kt`, `ShoppingScreenTest.kt`, `NewItemFormsRenderTest.kt`, `SpokenOnceTest.kt`, `SystemBarsTest.kt` y `AppThemeTest.kt`.
- Inspección visual directa en alta resolución de las 13 capturas de `capturas/`: `hoy.png`, `hoy-2x.png`, `menu.png`, `menu-1.5x.png`, `ingredientes.png`, `ingredientes-2x.png`, `ingredientes-noche.png`, `familia.png`, `familia-2x.png`, `cocina-2x.png`, `reloj.png`, `reloj-2x.png` y `reloj-girado-2x.png`.
- Comprobación de `evidencia.json` (`commit` `7bd4a326fb9ae66cbe411d5fffb411f59be8916d`, `base_commit` `53ca3d38ce47b29bc0dfa81e16266009eaad34ab`, `supersedes` `["feat-2026-12-25-pizarra-android"]`, 48 `owned_paths`, perfil `android` con `exit_code: 0`), recálculo manual de las 50 clases de `tests.txt` (**606 pruebas, 0 omitidas, 0 fallos o errores**, +9 respecto a ronda 2), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI de ejemplo no verificadas, 0 bloqueantes) y `mutaciones/resultados.txt` (**85 de 85** detectadas, coincidente con las 85 entradas de `mutaciones/errores.mjs`).
- Revisión estática de aislamiento entre cuentas/familias, destinatario en chats privados, permisos y concurrencia en las rutas modificadas (controles aplicables de seguridad en cliente).

### No ejecutada
- Sin ejecución de comandos, Gradle, compilación, pruebas unitarias, mutaciones ni escaneos independientes (encargo en solo lectura sin comandos).
- Sin cálculo independiente del SHA-256 de `evidencia.json` ni verificación directa con `git` sobre el árbol del repositorio.
- Sin prueba en teléfono real, con TalkBack, con diccionarios reales de `Hyphens.Auto` ni en Android 15 o posterior (también sin ejecutar por el implementador, declarado en `HANDOFF.md` y `CONTINUAR.md`).
- Sin ejecución automatizada de `owasp-compliance-checker` (no disponible en esta sesión).

No se han modificado archivos, creado commits ni lanzado subagentes.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
