Commit: ab38c0449fdf3e3eaded277a8fe768f5bdbb31ec
Evidencia-SHA256: fdde63209ed2411d648cccef812c5e6a51f6b909d7aee330d283036e40e88823
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

## 1. Resumen y criterio de cierre (ronda 1 de 3)

- **Qué impide aprobar:** **H291 (`Alta`, regresión introducida en `ab38c04`)**. Al mover el índice del modo cocina de `var index by remember { mutableIntStateOf(0) }` a `val index = cooking.index`, el detector de deslizamiento horizontal `.pointerInput(Unit)` (`CookingScreen.kt:175-184`) captura por valor el `Int` de la composición inicial y deja de avanzar o retroceder tras el primer gesto (incluso retrocediendo al deslizar hacia delante desde el paso 3 en adelante).
- **Qué puede ir a una tarea posterior (o aprovecharse al corregir H291, no impide aprobar):**
  - **H292 (`Baja`, documental):** matiz en `CONTINUAR.md:7607` sobre qué puntos de la entrada 3.1 no se han vuelto a mirar en el emulador (coherencia con `HANDOFF.md:29`).
  - **Reserva operativa previa a publicar Android:** comprobar en emulador y en teléfono real (con TalkBack y compilación release) todo lo corregido tras la primera revisión y la sensación del lanzamiento con la cabecera a la vista anotada en `HANDOFF.md:28`. Fusionar esta tarea en `main` no despliega servidor ni publica versión.
  - **Anteriores a esta tarea (ya repartidos o declarados):** pérdida de formularios al cambiar de pestaña o abrir la búsqueda (`H288`, en 3.2), edición de mensaje enviado (`R336`, en 3.2), destrucción del proceso en segundo plano y recreación al cambiar idioma o tamaño de letra.

---

## 2. Hallazgos

### H291 — Alta — Deslizar para cambiar de paso en el modo cocina deja de funcionar tras el primer gesto

**Regresión introducida por `ab38c04` (`diff-correccion.patch`). Impide aprobar.**

- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/CookingScreen.kt:132,175-184`
- **Causa:** Antes de `ab38c04` (en `6a3c020` y `5a4ec67`), `var index by remember { mutableIntStateOf(0) }` era una propiedad local delegada sobre `MutableIntState`; cualquier lambda que la leyera consultaba dinámicamente el valor vivo del estado. En `ab38c04`, esa línea se sustituyó por `val index = cooking.index` (`CookingScreen.kt:132`), que evalúa un `Int` primitivo local en cada composición. Sin embargo, el gesto horizontal sigue en `.pointerInput(Unit)` (`CookingScreen.kt:175-184`): como la clave `Unit` no cambia entre recomposiciones y `detectHorizontalDragGestures` corre en un bucle continuo (`awaitEachGesture`), la corrutina lanzada con el primer toque conserva indefinidamente el `index` capturado por valor en esa composición. Aunque `goTo` sí está actualizado con `rememberUpdatedState(::go)` (`CookingScreen.kt:151`), los argumentos `index + 1` e `index - 1` de `onDragEnd` (`CookingScreen.kt:180`) se calculan siempre con el índice congelado. (Las teclas de volumen en `.onKeyEvent`, líneas `187-195`, no sufren el fallo porque `Modifier.onKeyEvent` sustituye su callback en cada recomposición.)
- **Escenario concreto:**
  1. Quien cocina abre una receta de tres pasos («Paso 1», «Paso 2», «Paso 3»); la propia pantalla muestra la pista «Desliza o usa las teclas de volumen para cambiar de paso» (`CookingScreen.kt:477`).
  2. Desliza a la izquierda para pasar al Paso 2: `pointerInput(Unit)` arranca con `index = 0` capturado y llama a `goTo(0 + 1)` → avanza al Paso 2 (`cooking.index == 1`).
  3. Desliza de nuevo a la izquierda para pasar al Paso 3: `onDragEnd` vuelve a llamar a `goTo(0 + 1)` → `go(1)`, que sale inmediatamente por `to == index` (`CookingScreen.kt:146`). La pantalla no responde.
  4. Desliza a la derecha para volver al Paso 1: `onDragEnd` llama a `goTo(0 - 1)` → `go(-1)`, descartado por estar fuera de `0..steps.size`. Tampoco retrocede.
  5. Si usa el botón «Siguiente» para llegar al Paso 3 (`cooking.index == 2`) y desliza a la izquierda para terminar la receta: `onDragEnd` llama a `goTo(0 + 1)` → **retrocede al Paso 2** en lugar de avanzar a «¡Buen provecho!».
  6. Análogamente, si llega con botones al Paso 3 (`index = 2`) y hace allí su primer deslizamiento hacia delante (a «¡Buen provecho!», `index = 3`), al deslizar a la derecha para volver al Paso 3 ejecuta `goTo(2 - 1)` y salta directamente al Paso 2, quedando bloqueado.
- **Propuesta mínima:** Sustituir `val goTo by rememberUpdatedState(::go)` (`CookingScreen.kt:151`) por un desplazamiento relativo actualizado en cada recomposición —por ejemplo, `val stepBy by rememberUpdatedState { delta: Int -> go(index + delta) }`— y llamar a `stepBy(1)` / `stepBy(-1)` en `onDragEnd` (`CookingScreen.kt:180`) y a `stepBy(forward)` en `onKeyEvent` (`CookingScreen.kt:193`). Añadir una prueba Compose en `BackAndRotationTest.kt` (o `RecipeKitchenTest.kt`) que, con 3 pasos, avance dos veces deslizando a la izquierda y retroceda una deslizando a la derecha, comprobando el paso visible en cada movimiento.

### H292 — Baja — Imprecisión menor en `CONTINUAR.md` sobre qué cambios del 3.1 no se miraron en emulador

**Introducido por este cambio. Aplazable (no impide aprobar).**

- **Ubicación:** `CONTINUAR.md:7603,7607`
- **Descripción:** `CONTINUAR.md:7607` afirma «Mirado en el emulador (Android 13) antes de los arreglos de la revisión; las tres últimas cosas, solo con pruebas y capturas». La expresión «las tres últimas cosas» remite a los puntos `7604-7606` (aviso de cambios, cabeceras que se apartan y barras de claro/oscuro) y deja fuera tanto el nuevo seguimiento de paso y temporizador de `CookingSteps` (`CONTINUAR.md:7603`) como el ajuste del diálogo del chat con mensaje en camino (`CONTINUAR.md:7601`), que tampoco se han ejecutado en el emulador. `HANDOFF.md:29` sí los detalla con precisión.
- **Propuesta mínima:** Alinear `CONTINUAR.md:7607` con `HANDOFF.md:29` al actualizar el commit tras corregir H291 (p. ej., «lo corregido tras la primera revisión —temporizador al editar la receta, pregunta del chat, aviso de cambios, cabeceras al girar y barras de tema—, solo con pruebas y capturas»).

---

## 3. Dictamen sobre el comportamiento del modo cocina (`CookingSteps`) y R360 / H290 / R361

### Diseño de `CookingSteps` (`CookingScreen.kt:243-285`)
Salvando la regresión de deslizamiento recogida en **H291**, el diseño de `CookingSteps` **sí hace lo que espera quien está cocinando** cuando otra persona modifica la receta, y resuelve limpiamente **R360** y **H290** sin alterar el contrato del servidor ni de los demás clientes:

- **Seguimiento del paso en curso:** Si el paso sigue en su índice con el mismo texto, permanece ahí y conserva su instancia de `StepTimer` (incluidos `+1 min` añadidos o el estado en pausa), incluso si hay otro paso con el mismo texto en otra posición. Si se inserta o elimina algo delante o se reordenan los pasos y el texto aparece en un único lugar de la lista nueva, la pantalla sigue al paso hasta su nueva posición con el mismo temporizador en marcha (`CookingStepsTest.kt:40-67`, `BackAndRotationTest.kt:415-435`).
- **Cambios de minutos:** Con el mismo texto y nuevos minutos, si la cuenta estaba en marcha arranca una cuenta nueva con los nuevos minutos sin pararse (`CookingStepsTest.kt:69-78`); si estaba parada, permanece parada con los nuevos minutos.
- **Corrección de texto frente a sustitución o ambigüedad:** Cuando el texto anterior desaparece, `placeOf` solo lo interpreta como corrección si entre los vecinos previos más cercanos queda exactamente un paso que no estaba en la lista anterior (`CookingScreen.kt:279-281`). Con los mismos minutos conserva la cuenta; si cambian texto y minutos a la vez, si el paso se borra, si otro paso existente ocupa su hueco, si hay dos candidatos nuevos o dos copias iguales al moverlo, la pantalla deja visible el paso que ocupe el índice (o «¡Buen provecho!» si se borraron los últimos pasos) con su temporizador **parado y entero** (`CookingStepsTest.kt:99-151,179-188`). Ningún paso que nadie haya empezado arranca solo.
- **Emisión vacía intermedia al sincronizar:** `if (steps.isEmpty()) return` (`CookingScreen.kt:259`) impide olvidar `known` si los pasos viejos y nuevos llegan en dos emisiones (`CookingStepsTest.kt:166-176`), y `val timer = cooking.timer.takeIf { step != null }` (`CookingScreen.kt:135`) cancela `LaunchedEffect(timer, timer?.running)` mientras la lista está vacía para que el reloj no descuente ni suene sobre una pantalla sin paso, retomándose en cuanto llegan los pasos nuevos.
- **Límites conocidos (proporcionados y bien acotados):**
  - Sustituir el paso por uno completamente nuevo en el mismo hueco con exactamente los mismos minutos no se distingue de una corrección del texto sin identificadores estables en el servidor; está declarado en `HANDOFF.md:18`.
  - Si un paso tiene vecinos anterior y posterior con el mismo texto exacto y se corrige su propio texto, `indexOfLast` / `indexOfFirst` vacían el rango y paran el temporizador: fallo cerrado conservador, preferible a adivinar.

### Cierre de R361 (`FamilyChangeScreenTest.kt:573-574`)
- El gesto corto `drag((-30).dp, millis = 48)` tras el arrastre previo de `(-60).dp` sobre una cabecera de `100.dp` levanta el dedo con cabecera aún visible y comprueba que la inercia alcanza la lista (`list.firstVisibleItemIndex + list.firstVisibleItemScrollOffset > 0`), respaldado por la mutación `f7`. Queda cerrado.

---

## 4. Dictamen del rango completo (`6a3c020..ab38c04`) y contraste documental

### Rango completo (diseño, riesgo y aislamiento familiar)
- **Aislamiento entre familias:** Sin regresiones ni fugas nuevas. `chatOpen`, `conversationsOpen` e `initialConversation` siguen ligados a `activeFamilyId` (`RecetasApp.kt:409-413`), por lo que cambiar de familia cierra de inmediato los chats y descarta su borrador y diálogo de salida. `NoteForm`, `StockForm` y `RecipeForm` mantienen `formOwner()` sin alterar el destino de guardado; `DiscardedChanges` conserva el filtro por `activeFamilyId` y el lote congelado (`DiscardedChangesDialog.kt:30-45`); `RequestSessionTest.kt:436` distingue ya el acceso intermedio cancelado (`bea`) del final (`ana`, R350).
- **Navegación «Atrás»:** Jerarquía correcta de `BackHandler` en `MainShell` (`RecetasApp.kt:498-499`, búsqueda sobre cambio de pestaña), `ChatSheet` (`ChatSheet.kt:188`), `ConversationsScreen` (`ConversationsScreen.kt:75`), detalle y formulario de notas y despensa (`NotesScreens.kt:98,287`, `StockScreens.kt:108,316`), y bloqueo de salida mientras se guarda una receta (`RecipeFormScreen.kt:104,337`).
- **Preguntas antes de perder lo escrito:** `LeaveFormOnBack` (`SharedComposables.kt:154-180`) cubre todos los campos editables en notas, despensa, recetas (incluidos orden y filas de ingredientes/pasos) y chats (borrador y pie de foto, también desde la flecha del `TopAppBar`, `ChatSheet.kt:233`). La redacción del chat («¿Salir del chat?» / «Lo que no se haya enviado se perderá.» / «Seguir escribiendo») es exacta aunque haya un mensaje viajando por `viewModelScope`, y si el envío se confirma con la pregunta puesta el diálogo desaparece y `asking` se baja para no reabrirse al volver a escribir (`ChatSheetScreenTest.kt:114-144`).
- **Giro, modo noche, densidad y barras (`AndroidManifest.xml:22`, `MainActivity.kt`, `Pizarra.kt:129-145`, `RecipeDetailScreen.kt:142-167,209`):** Los 9 `configChanges` evitan recrear la actividad sin estado obsoleto en `MainActivity`; `BoardSystemBar` y `BehindSystemBars` reaccionan a `darkTheme` sin perder el color al volver de `RecipeDetail`, y `pastPhoto` se recalcula con `density` (`SystemBarsTest.kt:65-91`, `BackAndRotationTest.kt:365-379`).
- **Listas con el móvil girado y letra grande:** `HeaderAndList` (`SharedComposables.kt:133-150`) mantiene la identidad de nodos al cambiar el alto (sin perder foco ni texto en `ShoppingAddBar` ni la posición de lectura), prioriza apartar la cabecera antes de mover la lista y devolverla antes de activar `PullToRefreshBox`, y oculta `FamilyChats` al leer o escribir notas (`NotesScreens.kt:102-104`, `MainSections.kt:67-77`). `DiscardedChangesDialog.kt:50-71` hace desplazable el título con `heading()`, muestra recuento a partir de 2 avisos y usa `LazyColumn` con clave `occurrence` (verificado con 1.000 avisos).

### Contraste de `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md` con el código
- **`docs/roadmap.md:23-24,29`:** Coincide con el alcance implementado en 3.1 y con los pendientes repartidos en 3.2 (`H288`, `R329`, `R336`, `R337`, `R349`) y 6.2 (`R347`, `H283`).
- **`HANDOFF.md:1-37`:** Coincide con el código, los 23 `owned_paths`, las cifras de validación (`685` pruebas, `55/55` mutaciones, escaneo salida `0`), la nota sobre la inercia en `HeaderAndList` (`HANDOFF.md:28`), los residuos y lo no probado en emulador/teléfono.
- **`CONTINUAR.md:7598-7607`:** Refleja correctamente los cambios visibles, el nivel H y la ausencia de despliegue/versión, salvo el matiz menor de `CONTINUAR.md:7607` recogido en **H292**.

---

## 5. Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w31b/.superpowers/revision-66/`, sin ejecutar comandos, modificar archivos ni lanzar subagentes):**
  - `encargo-antigravity.md`, `diff-correccion.patch` (373 líneas), `diff-tarea.patch` (2.056 líneas), `ronda3-codex.md`, `ronda3-antigravity.md`, `log.txt`.
  - `evidencia.json`: commit (`ab38c0449fdf3e3eaded277a8fe768f5bdbb31ec`), `base_commit` (`6a3c0209536882b190400d87ed5e456be93f9a80`), `supersedes: ["fix-2026-12-23-atras-y-giro"]`, correspondencia exacta 1 a 1 entre los 23 `owned_paths` y `diff-tarea.patch`, perfil `android` con `exit_code: 0`.
  - `tests.txt`: recuento sumado clase a clase — 53 clases, 685 pruebas de Android (`+13` respecto a `5a4ec67`: `+12` en `CookingStepsTest`, `+1` en `BackAndRotationTest`), 0 omitidas, 0 fallos o errores.
  - `mutaciones/resultados.txt`: verificados 55 identificadores distintos (`55/55` detectados, incluidos `c1`–`c10` y `f7`).
  - `scan.txt`: Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 URI ficticias no verificadas (`example.test`) ajenas a esta tarea; sin bloqueantes.
  - Lectura de archivos completos en `fuentes/`: `CookingScreen.kt`, `CookingStepsTest.kt`, `BackAndRotationTest.kt`, `ChatSheet.kt`, `ChatSheetScreenTest.kt`, `ConversationsScreen.kt`, `DiscardedChangesDialog.kt`, `DiscardedChangesDialogTest.kt`, `FamilyChangeScreenTest.kt`, `MainSections.kt`, `NotesScreens.kt`, `StockScreens.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `RecetasApp.kt`, `SharedComposables.kt`, `Pizarra.kt`, `AndroidManifest.xml`, `MainActivity.kt`, `RecetasViewModel.kt`, `SystemBarsTest.kt`, `SpokenOnceTest.kt`, `RequestSessionTest.kt` (tramo modificado), `HANDOFF.md`, `CONTINUAR.md` (tramo reciente) y `roadmap.md`.
  - *Nota:* Las 685 pruebas, las 55 mutaciones y el escaneo de seguridad son evidencia aportada por el implementador, no ejecuciones independientes de esta sesión.
- **No ejecutado / pendiente:**
  - Ejecución de Gradle, mutaciones, escaneo de seguridad, comprobación criptográfica del SHA-256 de `evidencia.json` y `validate-review-ledger.mjs` (sesión de solo lectura sin comandos).
  - Reproducción dinámica de H291 en Robolectric/Compose (detectado por inspección estática del código y de las reglas de captura de Kotlin y `pointerInput(Unit)`).
  - Las capturas de `capturas/` no se abrieron de nuevo porque corresponden a la ronda 2 de la tarea anterior y esas pantallas no han cambiado desde entonces.
  - Por parte del implementador: sin probar en teléfono real, sin TalkBack, sin compilación release y sin volver a comprobar en emulador los arreglos posteriores a la primera revisión (incluida la brusquedad del lanzamiento con cabecera visible).
- **Revisiones pendientes:** ronda 1 de Codex sobre `ab38c0449fdf3e3eaded277a8fe768f5bdbb31ec`.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
