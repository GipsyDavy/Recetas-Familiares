Commit: d4924b7d9702ecfd2b65818f3eed845e40bebda3
Evidencia-SHA256: 6606b4c99446a3b6866ff11134059caa3dbecbff0a871d5739cfcc6c285e1f6d
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon xhigh]

## Dictamen de diseño y riesgo

### Qué entiende la persona al pedir la lista

- **Semana sin recetas:** en Android el botón aparece deshabilitado con la explicación clara debajo («Antes, planifica alguna receta esta semana.»), aunque si otro miembro vacía la semana antes de sincronizar se genera una lista vacía (ver H319). En escritorio el botón sigue habilitado y, tras consultar el servidor, avisa en la cabecera («Esta semana no tiene recetas. Añade alguna al menú y vuelve a probar.»). Si las recetas planificadas no tienen ingredientes, el servidor (sin cambios en esta tarea) crea una lista vacía en ambas plataformas.
- **Lista ya hecha:** ambas plataformas comparten exactamente el mismo diálogo («Ya hay una lista de esta semana: «...»» / «Si añades recetas al menú, la lista que ya tienes no cambia sola.») con tres opciones claras («Abrir lista», «Crear otra», «Cancelar»). En Android el layout de botones del diálogo no se adapta a letra grande (H316), y si se cambia de semana o se pasa a «Mes» mientras corre la consulta el texto «de esta semana» puede aparecer sobre otra vista (H317).
- **Sin conexión:** Android diferencia claramente el fallo previo («Para hacer la compra desde el menú hace falta conexión. Inténtalo cuando la tengas.») del fallo tras crear la lista («La lista ya está hecha. La verás en la compra cuando vuelva la conexión.»), aunque usa este segundo mensaje también ante fallos con conexión (H318). Escritorio avisa «No hay conexión; la lista no se ha generado. Prueba de nuevo.», salvo si se cambió de apartado entretanto, donde el fallo se silencia (H313), y ante errores distintos de 403/sin red dice «No se ha podido guardar» en lugar de hablar de generar la lista (H318).
- **Sin permiso:** el botón solo se muestra a `OWNER` y `ADMIN` en ambas plataformas, coherente con `ShoppingListService.requireEditor`. Si el permiso se revoca en el servidor con la pantalla abierta, el 403 devuelve un mensaje claro en ambas plataformas; en Android el diálogo de lista existente se cierra al perder `isAdmin`, mientras que en escritorio no se comprueba tras `refreshPersistedRole()` antes de abrir el diálogo (H320).
- **Cuando acaba estando en otra cosa:** el principio de no interrumpir es el adecuado, pero falla en dos casos concretos introducidos por esta tarea: en escritorio cambiar de apartado durante la comprobación previa cancela silenciosamente la creación en vez de dejar la lista en Compra (H313), y en Android salir de «Menú» y volver antes de que termine la petición deja los callbacks atados a un `MenuScreen` desmontado (H314).

### Decisiones dictaminadas

1. **No generar en Android si queda por descargar (`!syncUntilComplete()`) y aceptación de duplicado por carrera entre dos dispositivos:** decisión correcta y proporcional para una aplicación familiar. Evita duplicar listas por caché atrasada sin introducir bloqueos ni complejidad innecesaria en el servidor; solo conviene afinar el texto si falla por sincronización incompleta (H318).
2. **`asOneSession` en Android y `Scope` en escritorio:** en Android `asOneSession` ata correctamente la petición a la sesión activa al iniciar, evitando que salga con la sesión de otra persona, pero `syncUntilComplete()` no fija la familia ni se comprueba `stillHere()` antes de `generateFromMenu` (H315). En escritorio `ShoppingListRepository.Scope` fija familia y generación de caché (no `AppSession.Scope`) y no cubre el paso 1 (H320).
3. **Coherencia entre Android y escritorio:** buena paridad en nombre generado (`Menú del ... al ...`), detección de lista existente (`plannedFrom`/`plannedTo`), textos del diálogo y textos de ayuda (`HelpContent.kt` y `HelpContent.java`). La asimetría más visible está en el comportamiento al cambiar de apartado durante la petición (H313), en la comprobación previa de semana vacía (H319) y en los avisos de error/estado (H318).

### Reservas de `feat-2026-12-31-borrar-lo-que-se-ve` y arreglos de escritorio

- **R396:** bien resuelta (`RecipePhotoRepository.loadPhotos` devuelve las descargadas y `RecipeDetail` distingue las vistas al preguntar y las de esa primera descarga). El residuo declarado cuando la descarga es lenta y no acaba antes de preguntar es proporcionado y queda documentado en `HANDOFF.md`.
- **R397:** bien resuelta (`PhotoThumbnail` usa `OnlyIfUnchanged` con `Triple(id, url, thumbnailUrl)`).
- **R398 y H312:** bien resueltos (`exists` evita emitir `CHANGED_MEANWHILE` si la receta ya no está, y la pregunta espera a que `readIngredients` y `readSteps` no sean `null`). Dos matices menores quedan en H321.
- **R399:** bien resuelta (`ShoppingListItemEntity.seen()` conserva `id`), con un pequeño hueco de cobertura en la prueba (H321).
- **H260 (`NotesView.java:323`) y H261 (`DESIGN.md:140, 182`):** ambos correctos y quirúrgicos.

### Coherencia de la documentación con el código

- **`DESIGN.md`:** coherente con el código en ambos cambios (`Perfil > Apariencia` y borde en tinta de fichas seleccionadas) y el botón nuevo respeta paleta y tamaño mínimo táctil (54 dp en Android).
- **`docs/roadmap.md`:** la fila del sprint 5 refleja el alcance con R396–R399.
- **`HANDOFF.md` y `CONTINUAR.md`:** contradicen al código de escritorio en H313 («si se cambia de apartado... la lista queda en Compra»), sobreestiman la simetría de `Scope` con `asOneSession` en `HANDOFF.md:16` (H320), y `CONTINUAR.md` mantiene fecha `2026-12-24` en dos bloques situados detrás de `2026-12-31` (H321).

---

## Hallazgos

### Qué impide aprobar y qué puede ir a una tarea posterior

- **Impiden aprobar:** **H313** (Alta) y **H314** (Alta).
- **Conviene resolver en esta misma corrección (bajo coste), aunque no bloquean por sí solas:** **H315** (Media) y **H316** (Media).
- **Pueden ir a una tarea posterior:** **H317**, **H318**, **H319**, **H320** (salvo ajustar la línea de `HANDOFF.md` al corregir H313) y **H321** (todas Baja).

---

### H313 — Escritorio: cambiar de apartado durante la comprobación previa cancela silenciosamente la lista y contradice `HANDOFF.md` y `CONTINUAR.md`

- **Severidad:** Alta (impide aprobar)
- **Origen:** Introducido por esta tarea
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/WeeklyMenuView.java:506-563`, `HANDOFF.md:17`, `CONTINUAR.md:7637`
- **Escenario concreto:**
  1. En el menú semanal del escritorio, un administrador pulsa «Generar lista de la compra» en una semana con recetas y sin lista previa.
  2. El paso 1 (`shoppingStep`, líneas 512–515) ejecuta en un hilo virtual `loadForWeek(monday)` y `lists.loadAll()` (dos o más llamadas HTTP).
  3. Antes de que acabe el paso 1, la persona cambia a otro apartado (por ejemplo, pulsa «Compra», «Recetas», «Despensa», «Familia» o escribe en la búsqueda global). `MainWindow` retira `WeeklyMenuView` del centro y `getScene()` pasa a `null`.
  4. Al volver el paso 1 al hilo de JavaFX (línea 547), `stillHere(scope)` devuelve `false` porque exige `getScene() != null`, llama a `shoppingDone()` y **nunca ejecuta el paso 2 (`lists.generateFromMenu`)**.
  5. La lista **no se crea** y la persona no recibe ningún aviso. Además, si cambió de apartado cuando ya estaba en curso el paso 2, cualquier error (sin red, 403, fallo del servidor) también se descarta en silencio en la línea 553 (`if (stillHere(scope))`), y si se creó con éxito no aparece ningún aviso en la barra de estado global (`MainWindow.statusBar`).
  6. Esto contradice directamente `HANDOFF.md:17` y `CONTINUAR.md:7637`, donde se afirma que «si se cambia de apartado, de familia o de sesión no se abre ni se dice nada, y la lista queda en Compra» (además, al cambiar de familia o de sesión en el paso 1 tampoco se crea ni pertenece a la Compra de la nueva familia/sesión).
- **Propuesta mínima:** Ejecutar la comprobación (`loadForWeek` + `loadAll`) y, cuando haya recetas y no exista lista previa, `lists.generateFromMenu(...)` dentro del mismo trabajo en segundo plano, comprobando `scope.generation() == lists.generation()` (familia/sesión) para continuar y usando `getScene() != null && !monthView && monday.equals(weekStart) && !dialogOpen()` solo para decidir si abrir «Compra» / mostrar el diálogo o dar un aviso no intrusivo a través de `Consumer<String> status` de `MainWindow` (mismo patrón que `StockView` y `ChatView`). Actualizar `HANDOFF.md` y `CONTINUAR.md` para reflejar el comportamiento real separando cambio de apartado de cambio de familia/sesión.

### H314 — Android: salir de «Menú» y volver mientras se genera la lista deja los callbacks en una instancia desmontada de `MenuScreen`

- **Severidad:** Alta (impide aprobar)
- **Origen:** Introducido por esta tarea
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MenuScreen.kt:110-114, 146, 184`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:728-735`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainSections.kt:67`
- **Escenario concreto:**
  1. En Planificar > Menú (instancia 1 de `MenuScreen`), la persona pulsa «Generar lista de la compra». El `onClick` captura `free = { assigning == null && options == null }` y `{ alreadyMade = monday to it }` sobre los estados `remember` locales de esa instancia 1.
  2. Mientras `makeShoppingListFromMenu` está sincronizando, la persona pulsa «Compra» (o cambia a otro apartado) y vuelve a «Menú». Al cambiar `showShopping` en `Crossfade` (`MainSections.kt:67`) o `tab` en `AnimatedContent`, la instancia 1 de `MenuScreen` se desmonta y se monta una instancia 2 nueva con sus propios `assigning`, `options` y `alreadyMade`.
  3. Al volver a «Menú», `tab == MainTab.PLAN && !planShowsShopping && !searchActive` es de nuevo `true`, y `free()` lee los estados congelados (`null`, `null`) de la instancia 1 desmontada, por lo que `waiting()` devuelve `true`.
  4. **Si la semana ya tenía lista:** se invoca `onExisting(it)` en vez de `MENU_LIST_EXISTS`, pero ese lambda asigna `alreadyMade` en la instancia 1 desmontada. **No aparece ni el diálogo ni el snackbar**: el botón vuelve a «Generar lista de la compra» sin dar ninguna explicación.
  5. **Si la persona abrió las opciones de un plato o el selector de receta en la instancia 2:** `free()` sigue leyendo la instancia 1 (`true`), así que al terminar la lista `openShoppingList(id)` **le cierra la hoja abierta y la saca a «Compra»**.
- **Propuesta mínima:** En `MenuScreen`, añadir `var mounted by remember { mutableStateOf(true) }` con `DisposableEffect(Unit) { onDispose { mounted = false } }` e incluirlo en `free` (`val free = { mounted && assigning == null && options == null }`). Si se salió de esa instancia y se volvió, `waiting()` será `false` y siempre se emitirá el aviso (`MENU_LIST_EXISTS` / `MENU_LIST_READY`) sin escribir sobre estados muertos ni cerrar hojas abiertas. Añadir prueba en `MenuShoppingScreenTest`.

### H315 — Android: cambiar de familia justo tras pedir la lista puede sincronizar la familia nueva y generar en la anterior sin sincronizarla

- **Severidad:** Media
- **Origen:** Introducido por esta tarea
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:983-1002`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:840-845`
- **Escenario concreto:**
  1. Un administrador está en Familia A (`family = "fam-a"`) y pulsa «Generar lista de la compra».
  2. Mientras `syncUntilComplete()` espera a `syncMutex` (ocupado p. ej. por `refresh()` o `SyncWorker`) o entre rondas de `syncUntilComplete()`, la persona cambia a Familia B (`sessionStore.familyId = "fam-b"`).
  3. `SyncRepository.syncing` (`Repositories.kt:843`) toma `sessionStore.familyId` (ya `"fam-b"`), sincroniza **Familia B** y devuelve `true`.
  4. `makeShoppingListFromMenu` (`RecetasViewModel.kt:994-996`) no comprueba `stillHere()` tras el primer `syncUntilComplete()`: busca `listOfWeek("fam-a", monday)` sobre el Room **no sincronizado** de Familia A y llama a `generateFromMenu("fam-a", ...)`, pudiendo duplicar una lista ya existente de Familia A o generarla sin haber subido ingredientes editados sin red en Familia A.
  5. Si en ese mismo hueco se cierra la sesión antes de adquirir `syncMutex`, `currentSession()` es `null`, `syncUntilComplete()` devuelve `true` sin sincronizar y se intenta igualmente `generateFromMenu` (que `asOneSession` protege frente a suplantación de sesión, pero sobra la llamada).
- **Propuesta mínima:** Comprobar `if (!stillHere()) return@asOneSession null` inmediatamente después del primer `syncUntilComplete()` (o pasar `family` explícito a `syncUntilComplete(family)` abortando si la familia activa dejó de coincidir).

### H316 — Android: el diálogo de lista ya hecha agrupa «Cancelar» y «Crear otra» en un `Row` sin salto de línea

- **Severidad:** Media
- **Origen:** Introducido por esta tarea
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MenuScreen.kt:173-187`
- **Escenario concreto:** En `AlertDialog`, `dismissButton` coloca dos `TextButton` («Cancelar» y «Crear otra») dentro de un `Row` (`MenuScreen.kt:182-185`). Con escala de letra grande del sistema (`DESIGN.md` §3 «La regla del tamaño» y §8) en teléfonos de ancho normal (~360–411 dp), `Row` impide que ambos botones pasen a líneas distintas dentro del ancho del diálogo, comprimiendo y partiendo mal las etiquetas.
- **Propuesta mínima:** Reemplazar `Row` por `FlowRow(horizontalArrangement = Arrangement.End)` o agrupar los tres `TextButton` dentro de un único `FlowRow` en `confirmButton` (dejando `dismissButton = null`).

### H317 — Cambiar a «Mes» o a otra semana durante la petición sigue mostrando el diálogo «de esta semana» o sacando al usuario de la vista nueva

- **Severidad:** Baja (puede ir a una tarea posterior)
- **Origen:** Introducido por esta tarea
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/WeeklyMenuView.java:507, 516-537, 561-563`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MenuScreen.kt:146, 176`
- **Escenario concreto:** En escritorio, si la persona pulsa «Generar lista de la compra» en la semana 1 y cambia a la vista «Mes» o a la semana 2 antes de que termine el paso 1, `stillHere(scope)` sigue siendo `true` (`getScene() != null`): muestra «Esta semana no tiene recetas…» o el diálogo «Ya hay una lista de esta semana: «...»» sobre la vista de mes o sobre la semana 2 (especialmente confuso si la lista fue renombrada sin fechas), o cambia a «Compra» sacándola de la vista de mes. En Android ocurre lo análogo al cambiar de semana (`weekOffset`) mientras sincroniza.
- **Propuesta mínima:** En escritorio, exigir `!monthView && monday.equals(weekStart)` para abrir el diálogo o cambiar a «Compra» (en otro caso, dar aviso no intrusivo). En Android, comprobar que `monday` siga siendo la semana mostrada dentro de `free()`.

### H318 — Mensajes de error y de estado poco precisos en escritorio (fallo genérico) y en Android (sync incompleto o 500 tras crear)

- **Severidad:** Baja (puede ir a una tarea posterior)
- **Origen:** Introducido por esta tarea (reutilizando `ShoppingListView.NOT_SAVED`, que era anterior)
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/WeeklyMenuView.java:554`, `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:46, 748-753`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:122, 125, 993, 997, 1009-1013`
- **Escenario concreto:**
  1. En escritorio, si `loadForWeek`, `loadAll` o `generateFromMenu` fallan con un error distinto de sin conexión o 403 (p. ej. 500 o sesión caducada 401), `ShoppingListView.errorText` muestra «No se ha podido guardar. Prueba de nuevo.», hablando de «guardar» cuando se estaba consultando el menú o generando la lista.
  2. En Android, si `generateFromMenu` ya creó la lista (`created != null`) y el segundo `syncUntilComplete()` devuelve `false` (límite de rondas con conexión) o falla con 500, se emite `MENU_LIST_ON_ITS_WAY` («La lista ya está hecha. La verás en la compra cuando vuelva la conexión.»), atribuyendo el retraso a falta de conexión aunque haya red. Y si el primer `syncUntilComplete()` devuelve `false`, `MENU_LIST_FAILED` no aclara que aún quedan cambios por descargar.
- **Propuesta mínima:** En escritorio, pasar un texto genérico acorde («No se ha podido generar la lista. Prueba de nuevo.»). En Android, reservar «cuando vuelva la conexión» para `e is IOException` y usar «La lista ya está hecha. La verás en «Compra» en cuanto termine de actualizarse.» para los demás casos tras `created != null`.

### H319 — Android no vuelve a comprobar si quedan recetas en la semana tras sincronizar (puede crear una lista vacía)

- **Severidad:** Baja (puede ir a una tarea posterior)
- **Origen:** Introducido por esta tarea en Android (el servidor ya admitía semanas vacías antes de esta tarea)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MenuScreen.kt:144`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:993-996`, `backend/src/main/java/org/gipsybuho/recetasfamiliares/shopping/ShoppingListService.java:90-128`
- **Escenario concreto:** El teléfono tiene en caché una receta en la semana actual, pero otra persona la quitó del menú desde otro dispositivo. Al pulsar «Generar lista de la compra», `syncUntilComplete()` descarga el borrado del menú, pero `makeShoppingListFromMenu` no comprueba si la semana sigue teniendo platos con `recipeId != null` y llama al servidor, que crea una lista vacía «Menú del ...» y Android la abre vacía (en escritorio `WeeklyMenuView.java:513-519` sí lo impide).
- **Propuesta mínima:** Tras el primer `syncUntilComplete()`, comprobar en `menuItemDao` si la semana `monday..monday.plusDays(6)` sigue teniendo alguna receta y, si no, emitir el aviso de semana sin recetas.

### H320 — Escritorio: `ShoppingListRepository.Scope` no ata la llamada HTTP a `AppSession.Scope` ni cubre el paso 1 (y `HANDOFF.md` lo equipara a `asOneSession`)

- **Severidad:** Baja (puede ir a una tarea posterior, salvo precisar la frase en `HANDOFF.md`)
- **Origen:** Diseño de `ShoppingListRepository.Scope` anterior a esta tarea (`createList`), reutilizado aquí en `generateFromMenu` y paso 1 de `WeeklyMenuView`, y documentado en `HANDOFF.md:16`
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/ShoppingListRepository.java:53-67, 114-137`, `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/WeeklyMenuView.java:510-535`, `HANDOFF.md:16`
- **Escenario concreto:**
  1. `ShoppingListRepository.Scope` guarda `(familyId, generation)` de la caché, no `AppSession.Scope(login, familyId)`. El paso 1 (`loadForWeek` y `lists.loadAll()`) no recibe `scope`, y el paso 2 (`generateFromMenu`) comprueba `scope.generation() != generation()` antes de llamar a `api.post(...)` sin pasar `AppSession.Scope` (nota: `ApiClient.java` no estaba en `fuentes/` para verificar su lectura de tokens). Aunque en escritorio la ventana práctica es muy estrecha porque `doLogout()` retira la vista y `showLogin()` incrementa `generation` antes de mostrar el acceso a otra persona, la garantía no es equivalente a `asOneSession` de Android como sugiere `HANDOFF.md:16`.
  2. Si `refreshPersistedRole()` (`MainWindow.java:319`) cambia el rol de `ADMIN` a `MEMBER` en la misma familia mientras corre el paso 1, `generation` no cambia y `WeeklyMenuView` aún puede abrir `askAboutExisting` con «Crear otra» (el servidor rechaza con 403 y se muestra `FORBIDDEN`, sin escalada de privilegios).
- **Propuesta mínima:** Precisar en `HANDOFF.md` el alcance real de `Scope` en escritorio y comprobar `context.getSession().isAdmin()` antes de mostrar `askAboutExisting` / lanzar el paso 2. Llevar la vinculación de `ShoppingListRepository` a `AppSession.Scope` al sprint 6.2.

### H321 — Documentación y detalles menores en reservas R398/R399/H312

- **Severidad:** Baja (puede ir a una tarea posterior)
- **Origen:** Fechas en `CONTINUAR.md` y prueba de R399 introducidas por esta tarea; `collectAsState` sin `remember` en `RecipeDetailScreen.kt` anterior a esta tarea (tocado por R398)
- **Ubicación:** `CONTINUAR.md:7623-7640`, `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/DetailsAndDialogsTest.kt:458-460`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:189-190`
- **Escenario concreto:**
  1. `CONTINUAR.md` fecha los dos apartados del sprint 5 en `2026-12-24` colocados detrás de `2026-12-31`, cuando incluyen cambios y validaciones del `2026-12-31`.
  2. En `DetailsAndDialogsTest.kt:458-460`, para R399 se quitó `id = "s1"` de `same`, pero ninguno de los casos del bucle cambia solo `id` (p. ej. `listOf(same.copy(id = "i9"))`), de modo que volver a borrar `id` en `ShoppingListItemEntity.seen()` no haría fallar esa prueba unitaria.
  3. En `RecipeDetailScreen.kt:189-190`, `viewModel.ingredientsFor(recipe.id)` y `viewModel.stepsFor(recipe.id)` no van envueltos en `remember(recipe.id)` (a diferencia de `RecetasApp.kt:891` en `ShoppingListScreen`), creando un `Flow` nuevo en cada recomposición mientras se espera `readIngredients != null && readSteps != null`. (En H312, si en Room real el flujo de pasos/ingredientes vacíos llegara antes que el de `recipes`, podría emitirse `CHANGED_MEANWHILE` antes de que `exists` sea `false`, siempre en sentido conservador.)
- **Propuesta mínima:** Actualizar las fechas de `CONTINUAR.md`, añadir `listOf(same.copy(id = "i9"))` al bucle de `DetailsAndDialogsTest.kt:459` y envolver `ingredientsFor`/`stepsFor` en `remember(recipe.id)`.

---

## Validación ejecutada y no ejecutada

- **Revisado en esta sesión (solo lectura, sin ejecutar comandos):**
  - `diff-tarea.patch` completo (`f8ecd1f891d2911dc645fe0e8bd7213141d316cb..d4924b7d9702ecfd2b65818f3eed845e40bebda3`), `log.txt`, `evidencia.json`, `tests.txt` (Android 806 pruebas, 0 omitidas, 0 fallos; Escritorio 344 pruebas, 1 omitida en `TokenVaultTest`, 0 fallos) y `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 no verificados en fixtures `example.test`, 0 bloqueantes).
  - Archivos completos en `fuentes/` de Android, escritorio, servidor de referencia (`ShoppingListService.java`, `ShoppingListController.java`) y documentación (`HANDOFF.md`, `CONTINUAR.md`, `DESIGN.md`, `roadmap.md`).
- **No ejecutado ni verificado directamente por este revisor:**
  - Ejecución directa de pruebas Maven/Gradle ni comandos de gobernanza (sesión de solo lectura sin comandos).
  - `mutaciones/errores.mjs` y `mutaciones/resultados.txt`: no existían en esas rutas dentro de `C:/tmp/w5a/.superpowers/revision-70/` (tampoco `android.mjs`/`escritorio.mjs`), por lo que no se ha podido auditar directamente la tanda de 75 mutaciones declarada en `HANDOFF.md`.
  - Capturas de `capturas/`: no se indicaron nombres de archivo y no está permitido listar carpetas, por lo que no se han inspeccionado visualmente.
  - `ApiClient.java` (escritorio) y `ChatScreen.kt` / `ConversationsScreen.kt` (Android): fuera del paquete `fuentes/`, por lo que no se pudo inspeccionar cómo `ApiClient.post` lee el token ni cómo `ChatScreen` recoge `userMessage`.
  - Pruebas ya declaradas como no realizadas por el implementador: teléfono real, Android 15+, TalkBack, versión de publicación, instalador de escritorio, servidor de producción y recorrido reciente en emulador (el último es del 24-12).
