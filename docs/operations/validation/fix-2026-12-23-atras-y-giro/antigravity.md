Commit: 5bd17ac0629c276321fc6ad5cf8d97f6e2d9a076
Evidencia-SHA256: d4324ad03cab26060e93f3da6e238ac7401f56b7712157acb94addeb20b5ba4
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

## Resumen y criterio de cierre

- **Impiden aprobar (introducidos por este cambio):** **H284** y **H285** (ambas `Alta`), ambos en `HeaderAndList` (no probado en emulador) y que rompen la navegación natural de las listas con el móvil girado (R348).
- **Aplazables a una tarea posterior (sprint 3.2):** **H286** (`Media`, anterior al cambio), **H287** (`Baja`) y **H288** (`Baja`; los ajustes de documentación y `enabled = !saving` pueden entrar de paso al corregir H284/H285).
- **Valoración del resto del alcance:**
  - **«Atrás» y aislamiento:** coherente y sin regresiones de privacidad entre familias en chats (`ChatSheet`, `ConversationsScreen`), notas, despensa, recetas, cocina, compra, búsqueda y cambio de apartado. El cambio en `RequestSessionTest.kt:436` (R350) distingue bien el segundo acceso del tercero.
  - **Pérdida de lo escrito y temporizador:** `LeaveFormOnBack` cubre todos los campos de `NoteForm`, `StockForm` y `RecipeForm` (incluidos ingredientes, pasos y su orden), con confirmación segura («Atrás» sobre el diálogo vuelve a editar). `CookingScreen` (`ticking` compartido por paso) mantiene el temporizador en marcha al sincronizar o al cambiar los minutos del paso actual. En `ChatSheet`, «Atrás» cierra el chat descartando el borrador sin preguntar, comportamiento coherente con el botón superior de volver y habitual en mensajería.
  - **`configChanges` frente a guardar estado:** **proporcionado** para esta app familiar de una sola `Activity` en Compose puro (`MainActivity.kt` no usa vistas XML ni cachea recursos de configuración). Conserva paso, temporizador, formularios dinámicos y «Más tarde» (R193) con cambio mínimo, y evita relanzar `POST_NOTIFICATIONS` y `refresh()` en cada giro. Dejar fuera `fontScale`, `locale` y `layoutDirection` es conservador; la pérdida tras cierre del proceso en segundo plano es un límite conocido y declarado con honestidad.

---

## Hallazgos

### H284 — Alta (introducido por este cambio; impide aprobar)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainSections.kt:75-85` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/NotesScreens.kt:99-192`
- **Problema:** En `FamilyScreen`, `HeaderAndList` envuelve a `NotesScreen`, lo que deja `PullToRefreshBox` (`NotesScreens.kt:99`) **dentro** del `verticalScroll` exterior —al revés que en `StockList` (`StockScreens.kt:110,138`) y `ShoppingListDetail` (`RecetasApp.kt:790,886`), donde `PullToRefreshBox` queda fuera—. Además, `SearchField("Buscar notas")` (`NotesScreens.kt:129`) y `AddButton("Nota", ...)` (`NotesScreens.kt:191`) quedan dentro de `NotesScreen`, fuera de `header`.
- **Escenario concreto:**
  1. En `Familia` con el móvil girado (`height < 360.dp`, ej. `568×320` o `640×320`), la persona desliza hacia arriba para apartar «Chat familiar» y «Chat privado» y ver las notas. `NotesScreen` (`PullToRefreshBox`) pasa a ocupar toda la altura visible (`Box(Modifier.height(height))`).
  2. Cuando intenta volver arriba a los chats deslizando hacia abajo desde la lista de notas (o desde `NoteDetail` / `NoteForm`), `PullToRefreshBox` intercepta el `onPostScroll` descendente para iniciar la actualización en vez de pasárselo al `verticalScroll` de `HeaderAndList`: la persona queda atrapada en las notas salvo que arrastre justo sobre la caja no desplazable «Buscar notas» o cambie de pestaña.
  3. Con letra al doble (`capturas/hoja-Grande.png`, fila 3 derecha), tras apartar los chats, «Buscar notas» sigue ocupando casi media pantalla y corta el cuerpo de la nota; antes de desplazar (`hoja-Grande.png`, fila 3 izquierda), `+ Nota` queda fuera de pantalla y, al abrir `NoteForm` o `NoteDetail`, las dos tarjetas de chat siguen ocupando el arranque de la vista.
- **Propuesta mínima:** Dejar `PullToRefreshBox` fuera de `HeaderAndList` igual que en Despensa y Compra (p. ej. pasando los chats como cabecera a `NotesScreen` para que en la vista de lista `HeaderAndList` aparte tanto los chats como «Buscar notas», manteniendo `+ Nota` visible y sin mostrar los chats encima de `NoteForm`/`NoteDetail`). Cubrir en `FamilyChangeScreenTest` el gesto de vuelta hacia arriba desde la lista de notas hasta volver a ver «Chat familiar».

### H285 — Alta (introducido por este cambio; impide aprobar)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/SharedComposables.kt:125-135` (usado en `MainSections.kt:75`, `StockScreens.kt:138`, `RecetasApp.kt:886`)
- **Problema:** `HeaderAndList` anida un `LazyColumn` dentro de `Column(Modifier.verticalScroll(rememberScrollState()))` sin `NestedScrollConnection` de pre-scroll. En Compose, `Modifier.verticalScroll` solo consume desplazamiento sobrante en `onPostScroll` (después del hijo).
- **Escenario concreto:**
  1. Con el móvil girado (`640×320`, `capturas/hoja-Normal.png`, fila 2 izquierda) y una lista real con varios elementos (p. ej. 10 productos en Despensa o Compra, o 10 notas en Familia), la persona apoya el dedo en la parte visible de la lista y desliza hacia arriba para recorrerla. El `LazyColumn` interior consume todo el gesto y hace desfilar la lista entera por la franja estrecha inferior mientras la cabecera («Buscar en la despensa» + filtros, `ShoppingAddBar` o chats) no se aparta hasta llegar al último elemento.
  2. En `ShoppingListDetail` (`RecetasApp.kt:886`), al sumar barra superior, barra de pestañas, el selector «Menú / Compra» (`MainSections.kt:50`) y el relleno exterior, `maxHeight` ya baja de `360.dp` incluso en vertical en pantallas compactas (`568 dp` o `640 dp` con barras del sistema), reproduciendo el mismo comportamiento rígido.
  3. `conElMovilGiradoYLetraGrandeSeLlegaACadaLista` (`FamilyChangeScreenTest.kt:492-516`) no lo detectó porque solo pone 1 elemento por lista y arrastra sobre la cabecera; además `HeaderAndList` no se probó en emulador ni aparece `ShoppingListDetail` en `capturas/`.
- **Propuesta mínima:** Añadir en `HeaderAndList` (cuando `short == true`) un `Modifier.nestedScroll(...)` cuyo `onPreScroll` consuma el arrastre hacia arriba (`available.y < 0f`) mientras `scrollState.value < scrollState.maxValue`, apartando primero la cabecera aunque el gesto empiece en la lista. Ampliar `FamilyChangeScreenTest` con varios elementos (p. ej. 10) deslizando desde un elemento de la lista, y generar captura de `ShoppingListDetail`.

### H286 — Media (anterior al cambio; aplazable a 3.2)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/DiscardedChangesDialog.kt:46-64`
- **Problema:** El paso a `LazyColumn` (R201) y el contador «Son N avisos.» (H180) funcionan bien en vertical, pero `AlertDialog` mantiene fijos fuera del `LazyColumn` el título (`headlineSmall`), los botones («Más tarde» / «Entendido») y sus márgenes.
- **Escenario concreto:** Con el móvil girado (`568×320`) y letra al doble (`fontScale = 2f`), el título «Cambios que no se han guardado» (2 líneas a ~48 sp), los márgenes de `AlertDialog` y los botones consumen casi toda la altura del diálogo (~260 dp de ~270–290 dp), dejando al `LazyColumn` menos de una línea legible. Como `dismissOnBackPress = false`, en esa posición no se pueden leer los avisos sin girar el móvil o cerrar a ciegas. `DiscardedChangesDialogTest` solo prueba tamaño de letra normal y vertical.
- **Propuesta mínima:** En el sprint 3.2 (o aquí si se prefiere), permitir que el título se desplace junto al contenido en pantallas bajas (o usar un diálogo con cuerpo desplazable y botones fijos compactos) y añadir una prueba en `DiscardedChangesDialogTest` con `w568dp-h320dp` y `fontScale = 2f`.

### H287 — Baja (parte anterior al cambio y parte nueva; aplazable a 3.2)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeFormScreen.kt:96-104,337` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/SharedComposables.kt:139-147`
- **Problema:** Tres detalles menores en formularios:
  1. Mientras `saving == true` en `RecipeForm`, `if (saving) BackHandler {}` bloquea «Atrás» y `Button(enabled = !saving)` bloquea «Guardar», pero `OutlinedButton(onClick = onCancel)` (`RecipeFormScreen.kt:337`, anterior al cambio) sigue activo y permite cerrar el formulario antes de conocer el resultado.
  2. `RecipeForm` inicializa sus estados con `remember(initial)`, `remember(initialIngredients)` y `remember(initialSteps)` (`RecipeFormScreen.kt:71-94`), mientras `LeaveFormOnBack` hace `val opened = remember { typed() }` sin claves (`SharedComposables.kt:140`). Si `initialIngredients`/`initialSteps` llegan tras la primera composición o cambian por sincronización mientras el formulario está abierto (no he leído `RecipeScreens.kt`, fuera de las fuentes entregadas, para confirmar cómo los pasa; `BackAndRotationTest` solo prueba `RecipeForm` con `initial = null`), «Atrás» preguntará «¿Salir sin guardar?» sin haber modificado nada (fallo conservador, no pierde datos).
  3. El texto «Se perderá lo que has escrito.» (`SharedComposables.kt:147`) es claro al teclear, pero algo estrecho si solo se marcó «Fijar nota», se eligió fecha/dificultad o se reordenó/quitó un ingrediente o paso.
- **Propuesta mínima:** Añadir `enabled = !saving` en `RecipeFormScreen.kt:337`; revisar si `RecipeScreens.kt` pasa ingredientes/pasos de forma asíncrona (en su caso, pasar las claves iniciales a `LeaveFormOnBack` y añadir prueba con `initial != null`); valorar «Se perderán los cambios.» en `SharedComposables.kt:147`.

### H288 — Baja (documentación; ajustable en la corrección o en 3.2)
- **Ubicación:** `HANDOFF.md:21-22`, `docs/roadmap.md:24`, `CONTINUAR.md:7598`
- **Problema:**
  1. `HANDOFF.md:21` declara como residuo anterior perder un formulario a medias al cambiar de pestaña o abrir la búsqueda, pero omite que en `Familia` las tarjetas de chat siguen visibles sobre `NoteForm` (`MainSections.kt:75-85`) y abrir un chat también descarta la nota sin preguntar (`RecetasApp.kt:501-513`, anterior al cambio; desaparece si H284 retira los chats del formulario). Además, `docs/roadmap.md:24` (sprint 3.2) no recoge esa pérdida de formularios de receta/nota/despensa (solo cita Compra/Menú y chats en R329/R336/R337).
  2. `HANDOFF.md` no menciona lo no ejecutado (teléfono real, TalkBack, release y `HeaderAndList` en emulador) ni que `fontScale`/`locale`/`layoutDirection` siguen recreando la actividad.
  3. En `CONTINUAR.md:7598`, la entrada `## 2026-12-24 - «Atrás» y giro en Android (3.1)` aparece fechada el `2026-12-24` debajo de `## 2026-12-26 - Pizarra en Android...`, siendo los commits del `2026-12-31`.
- **Propuesta mínima:** Añadir el residuo de formularios en `docs/roadmap.md:24`, dejar constancia breve de lo no probado en `HANDOFF.md` y corregir la fecha en `CONTINUAR.md:7598`.

---

## Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura, sin ejecutar comandos ni modificar archivos):**
  - `diff-tarea.patch`, `log.txt`, `tests.txt` (657 pruebas de Android, 0 omitidas, 0 fallos), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI ficticias no verificadas en archivos previos), `evidencia.json` (`exit_code: 0` sobre `5bd17ac`), `mutaciones/resultados.txt` (34/34 mutaciones detectadas), capturas `capturas/hoja-Grande.png` (`568×320`, `fontScale = 2f`) y `capturas/hoja-Normal.png` (`640×320`), y los 20 archivos completos entregados en `fuentes/`.
- **No revisado / no ejecutado:**
  - No se ejecutaron pruebas ni compilaciones desde esta sesión (modo solo lectura).
  - Archivos fuera de `fuentes/` no leídos (en particular `RecipeScreens.kt` y `ProfileScreen.kt`).
  - Por parte del implementador (declarado en el encargo): sin probar en teléfono real, sin TalkBack, sin compilación release, y `HeaderAndList` sin probar en emulador ni con captura de `ShoppingListDetail` (`Compra`).
- **Revisiones pendientes:** tras corregir H284 y H285 y renovar evidencia, ronda 2 de Google Antigravity y revisión de Codex.
