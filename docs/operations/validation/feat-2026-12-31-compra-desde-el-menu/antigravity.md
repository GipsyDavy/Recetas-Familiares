Commit: 752b2ffa9be1d8c055cd640cd33831b2d28b41f9
Evidencia-SHA256: 522da591dae2bb081b69b7e2043c1b0d77eb4c1e6bcd635f107a548db1be261e
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon xhigh]

## Dictamen de diseño y riesgo (ronda 2 de 3)

**Ningún hallazgo impide aprobar esta tarea.** Los bloqueantes de la ronda 1 de ambos revisores (`H313`, `H314`, `R400`–`R404`) y el resto de hallazgos de la ronda 1 (`H315`–`H321`, `R405`–`R408`) quedan resueltos o acotados con residuos documentados y proporcionados. Las cuatro observaciones nuevas (`H322`–`H325`) son todas de severidad **Baja** y pueden ir a una tarea posterior (en especial `H322`, alineada con el sprint 6.2).

### Estado de H313 a H321 (y correspondencia con R400–R408)

| Hallazgo | Estado | Verificación en `752b2ff` |
|---|---|---|
| **H313** (y R406) | **Cerrado** | `WeeklyMenuView.java:518-563` reúne la comprobación del menú, la lectura de listas y la generación en un único trabajo en segundo plano (`weekList`) que solo se detiene al cambiar de familia/sesión (`scope.generation()`). Irse a otro apartado deja la lista hecha y avisa en `statusBar`, también ante fallo (verificado en `Compra12`). Queda el matiz menor de `H322` en `loadForWeek` y de `H323` en los avisos. |
| **H314** (y R403) | **Cerrado** | `MenuScreen.kt:116-120` marca `here = false` en `DisposableEffect(Unit) { onDispose { ... } }` y `free(week)` exige `here`. Al salir y volver se trata la instancia anterior como desmontada y se emite `MENU_LIST_READY` / `MENU_LIST_EXISTS` sin escribir en estados muertos ni cerrar hojas abiertas (`MenuShoppingScreenTest.siSeSaleDelMenuYSeVuelveSeDiceYSigueLoQueSeHacia`). |
| **H315** (y R401) | **Cerrado** | `SyncRepository.syncing`, `pushThenPull` y `syncUntilComplete` (`Repositories.kt:845-851, 1163, 1176-1185`) fijan la familia explícita también al esperar `syncMutex` y entre rondas (`SyncRepositoryTest` y `MenuShoppingListTest`). Sin argumento `family`, el resto de llamadas conserva su comportamiento. |
| **H316** | **Cerrado** | `MenuScreen.kt:188-191` sustituye `Row` por `FlowRow(horizontalArrangement = Arrangement.End)`. Cubierto en `MenuShoppingScreenTest.conLaLetraGrandeLosBotonesDeLaPreguntaNoSeParten` (`w280dp`, `fontScale = 2f`, 1 línea por botón). |
| **H317** (y R404) | **Cerrado** | Android comprueba la semana actual dentro de `free(week)` (`MenuScreen.kt:119-120`). Escritorio recibe `() -> "menu".equals(activeView)` desde `MainWindow.java:212` (actualizado al pulsar en `MainWindow.java:489`, antes del fundido de 180 ms) y `inWeek(monday)` exige `selected.getAsBoolean() && getScene() != null && !monthView && monday.equals(weekStart)` (`WeeklyMenuView.java:576-579`). Cubierto en `MenuShoppingScreenTest` y `Compra12`. |
| **H318** | **Cerrado** | Escritorio usa `ShoppingListView.errorText(ex, ..., "No se ha podido generar la lista. Prueba de nuevo.")` (`WeeklyMenuView.java:528-529`, `ShoppingListView.java:748-756`). Android diferencia `MENU_LIST_ON_ITS_WAY` (solo `IOException` tras crear) de `MENU_LIST_DOWNLOADING` (resto de fallos o sync incompleto tras crear) y añade `MENU_LIST_INCOMPLETE` y `MENU_LIST_EMPTY_WEEK` (`RecetasViewModel.kt:121-128, 1003-1025`). |
| **H319** | **Cerrado** | `MenuItemRepository.hasRecipes(family, monday)` (`Repositories.kt:1872-1875`) comprueba en Room tras el primer `syncUntilComplete(family)` que siga habiendo platos con `recipeId != null` en la semana (`RecetasViewModel.kt:1004`), tanto con `another = false` como con `true`, antes de pedir la lista. |
| **H320** (y R400) | **Cerrado (con residuo documentado)** | `ShoppingListRepository.Scope` guarda `AppSession.Scope` y `generation` (`ShoppingListRepository.java:144-153`); `loadAllForSure`, `generateFromMenu` y `createList` usan `api.as(scope.account())` (`ShoppingListRepository.java:68, 164, 172`), verificado con `ApiClient.java:65-67, 273-345` y `AppSession.java:115-133`. `HANDOFF.md:16` refleja el alcance real. Perder el rol con el diálogo abierto queda como residuo en `HANDOFF.md:27` (el servidor impone 403 en `ShoppingListService.requireEditor` y se explica con `FORBIDDEN`). |
| **H321** (y R407) | **Cerrado** | Fechas de `CONTINUAR.md:7623, 7633` corregidas a `2026-12-31`; prueba de sustitución exclusiva de `id` añadida en `DetailsAndDialogsTest.kt:460`; `ingredientsFor` y `stepsFor` envueltos en `remember(recipe.id)` (`RecipeDetailScreen.kt:189-190`); `RecetasViewModel.tellRecipeChanged` (`RecetasViewModel.kt:734-737`) consulta Room antes de emitir `CHANGED_MEANWHILE` (R407). |

También quedan verificados en el rango completo `R402` (`loadAllForSure` comprueba unicidad de identificadores y constancia de `totalItems` en todas las páginas con hasta `MAX_READS = 3` intentos en `ShoppingListRepository.java:66-99`, con el residuo equivalente a la carrera entre dos dispositivos), `R405` (`_makingShoppingList.value = false` en `finally` antes de `_userMessage.emit(problem)` en `RecetasViewModel.kt:1027-1030`), `R408` (definiciones y arneses en `mutaciones/`, sin dar por cazadas excepciones sin aserción) y las reservas previas `R396`–`R399`, `H312`, `H260` y `H261`.

### Sobre las demás escrituras de `ShoppingListRepository` en escritorio

**Ninguna de `renameList`, `checkItem`, `addItem`, `updateItem`, `deleteItem` ni `deleteList` debe entrar en esta tarea.** Son anteriores al sprint 5, no las toca la generación desde el menú y ampliar aquí sus firmas y llamadas en `ShoppingListView` mezclaría el alcance del sprint 5 con el del sprint 6.2 (que trata la vinculación a sesión y cierre en escritorio). Mantenerlas para el sprint 6.2 es la opción más quirúrgica y proporcionada. Lo mismo aplica a `MenuRepository.loadForWeek` (solo lectura; ver `H322`).

### Qué entiende la persona con los avisos nuevos (Android y escritorio)

- **Android:** los ocho mensajes nuevos (`MENU_LIST_*` en `RecetasViewModel.kt:121-128`) son claros, breves y sin jerga. Distinguen con acierto qué ocurrió y qué hacer: falta de red antes de crear (`MENU_LIST_NEEDS_NETWORK`), corte de red tras crear (`MENU_LIST_ON_ITS_WAY`), descarga aún en curso tras crear sin culpar a la red (`MENU_LIST_DOWNLOADING`), cambios pendientes por descargar antes de decidir (`MENU_LIST_INCOMPLETE`), semana vaciada entretanto (`MENU_LIST_EMPTY_WEEK`), falta de permiso (`FORBIDDEN_SHOPPING`), lista ya existente o recién creada mientras se está en otra cosa (`MENU_LIST_EXISTS` / `MENU_LIST_READY`) y error genérico (`MENU_LIST_FAILED`). Además, al entrar en chat familiar o chats privados, `ChatScreen.kt:42` y `ConversationsScreen.kt:79-81` recogen `viewModel.userMessage`, de modo que los avisos no se pierden mientras se chatea.
- **Escritorio (cabecera del menú y barra de abajo `statusBar`):**
  - Los textos son claros y coherentes con Android: ajustan «Esta semana» / «Esa semana» cuando la semana está vacía según siga en ella o no (`WeeklyMenuView.java:555`), avisan en la barra inferior al irse a otro apartado, buscar, pasar a «Mes» o cambiar de semana, y ya no hablan de «guardar» cuando falla generar la lista (`WeeklyMenuView.java:528-529`).
  - Dos matices menores de experiencia de uso quedan registrados en `H323`: si el aviso llega mientras está abierto `RecipePicker` o `confirmRemove`, se escribe en `statusLabel` del menú y al confirmar la acción `change()` lo sobreescribe de inmediato; y los avisos o errores enviados a `statusBar` permanecen visibles en la barra inferior hasta que otra acción escriba en ella o se cierre sesión.

### Coherencia de la documentación con el código

- **`DESIGN.md`:** coherente con el código (`Perfil > Apariencia` en línea 140 y borde en tinta de fichas seleccionadas en línea 182). El botón nuevo respeta paleta, tipografía y tamaño táctil (`54 dp` en Android; `action-button-primary` con icono `BASKET` en `capturas/menu-listo.png`).
- **`docs/roadmap.md`:** la fila del sprint 5 (línea 27) refleja correctamente el alcance y las reservas `R396`–`R399`.
- **`CONTINUAR.md`:** fechas corregidas a `2026-12-31` y descripción fiel al código en sus tres apartados (Android, escritorio y reservas del 3.2). `HelpContent.kt` y `HelpContent.java` también coinciden con el comportamiento real del servidor y clientes.
- **`HANDOFF.md`:** casi íntegro y preciso, salvo una imprecisión en la línea 17 sobre qué ocurre al cambiar de familia durante la operación en Android (`H324`).

---

## Hallazgos

### Qué impide aprobar y qué puede ir a una tarea posterior

- **Impiden aprobar:** Ninguno.
- **Pueden ir a una tarea posterior (todas Baja):** **H322** (sprint 6.2), **H323**, **H324** y **H325**.

---

### H322 — Escritorio: `MenuRepository.loadForWeek` en `weekList` no usa `scope` (ni `api.as`) y `loadAllForSure` no corta antes si `generation` ya cambió

- **Severidad:** Baja (aplazable al sprint 6.2)
- **Origen:** `MenuRepository.loadForWeek` es anterior a esta tarea; su uso dentro del flujo nuevo `WeeklyMenuView.weekList` se introduce aquí.
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/WeeklyMenuView.java:541-548`, `desktop/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/MenuRepository.java:24-30`, `desktop/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/ShoppingListRepository.java:66-75`
- **Escenario concreto:**
  1. En el escritorio, Ana pulsa «Generar lista de la compra» en la familia A y, justo antes de que el hilo virtual ejecute `weekList(...)`, cierra sesión y entra Luis (o Ana cambia a la familia B).
  2. `MenuRepository.loadForWeek(monday)` lee `session.getFamilyId()` (sin `scope.familyId()`) y llama a `api.get(...)` (sin `api.as(scope.account())`), por lo que puede emitir un `GET` de solo lectura sobre la familia nueva o con la cuenta recién entrada.
  3. Si solo cambió de familia, `loadAllForSure(scope)` tampoco comprueba `scope.generation() != generation()` antes de paginar, así que puede realizar entre 1 y 3 lecturas `GET` sobre la familia A antes de que `generateFromMenu` aborte y `Platform.runLater` descarte el resultado.
  4. No hay fuga de datos ni escritura cruzada: los resultados no entran en caché ni en la interfaz, y tanto `loadAllForSure` como `generateFromMenu` van atados a `scope.account()` y `scope.generation()`. (Nota: `AppContext.java` no estaba en `fuentes/` para verificar el orden exacto entre `session.switchFamily` y `clearCache` dentro de `context.switchActiveFamily`.)
- **Propuesta mínima:** En el sprint 6.2, añadir una sobrecarga `MenuRepository.loadForWeek(AppSession.Scope, LocalDate)` con `api.as(scope)` y comprobar `scope.generation() != generation()` al entrar en `weekList` / `loadAllForSure` para evitar `GET` innecesarios tras cambiar de familia o cuenta.

### H323 — Escritorio: un aviso con `RecipePicker` o confirmación abiertos se pierde al confirmar, y los avisos en `statusBar` no se limpian después

- **Severidad:** Baja (aplazable)
- **Origen:** `WeeklyMenuView.tellAboutList` se introduce en esta tarea; la persistencia de `MainWindow.statusBar` es anterior y ahora recibe avisos y errores transitorios de esta operación.
- **Ubicación:** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/WeeklyMenuView.java:471-503, 551-570`, `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/MainWindow.java:132-135, 538-545`
- **Escenario concreto:**
  1. **Sobreescritura tras diálogo modal:** mientras se genera la lista en el menú semanal, la persona abre `RecipePicker` (`chooseDish`) o `confirmRemove` en esa misma semana. Si la generación termina o falla antes de cerrar el diálogo, `tellAboutList` comprueba `inWeek(monday)` (`true`) y escribe el aviso en `statusLabel` (detrás del diálogo). En cuanto la persona pulsa «Añadir al menú» o «Quitar», `change()` (`WeeklyMenuView.java:473, 484, 493`) sustituye `statusLabel` por «Añadiendo…» / «Quitando…» y luego `refresh()` por «Cargando…» y el recuento de platos, borrando el aviso o error antes de que pueda leerlo.
  2. **Barra inferior persistente:** cuando un aviso o error de generación va a `statusBar` (p. ej. al cambiar de apartado o de semana), `MainWindow` no limpia `statusBar` al navegar a «Compra» ni cuando un segundo intento en el menú termina con éxito abriendo «Compra»; el mensaje antiguo (incluso «No se ha podido generar la lista. Prueba de nuevo.») queda fijo abajo hasta que otra pantalla escriba en la barra o se cierre sesión.
- **Propuesta mínima:** En `tellAboutList`, usar `if (watching(monday))` en lugar de `if (inWeek(monday))` para enviar a `statusBar` cuando haya un diálogo modal delante, y limpiar `statusBar` (o confirmar el estado) cuando la persona abra la lista recién generada o entre en «Compra».

### H324 — `HANDOFF.md` atribuye a ambas plataformas cancelar antes del POST al cambiar de familia, mientras Android termina la lista en la primera familia

- **Severidad:** Baja (aplazable)
- **Origen:** Introducido en esta tarea (`HANDOFF.md:17`, frente a `RecetasViewModel.kt:999-1015`).
- **Ubicación:** `HANDOFF.md:17`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:999-1015`, `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1401, 1423`
- **Escenario concreto:**
  1. `HANDOFF.md:17`, dentro del apartado general «No interrumpe», afirma: «Al cambiar de familia o de sesión no se sigue ni se dice nada: si aún no se había pedido, no se hace.»
  2. En escritorio eso coincide con el código (`ShoppingListRepository.generateFromMenu` comprueba `scope.generation() != generation()` antes del POST). En Android (`RecetasViewModel.kt:1001-1015`), en cambio, `makeShoppingListFromMenu` no comprueba `stillHere()` antes de `generateFromMenu`: si se cambia de familia durante el primer `syncUntilComplete(family)`, la lista **sí se termina** en la familia original (sin abrirse ni avisar en la nueva), tal como describe el propio encargo y sin contradicción en `CONTINUAR.md:7629, 7637`. Solo un cambio de *sesión* frena la petición en Android (`asOneSession`).
  3. Matiz técnico ligado en Android (`Repositories.kt:1401, 1423`): si durante ese primer `syncUntilComplete(family)` ocurre a la vez un 409 o 400 **y** la persona cambia de familia antes de terminar la recuperación, `pushThenPullLocked` sí descarga el estado del servidor (evitando duplicar listas), pero omite el reintento de subida porque exige `sessionStore.familyId == familyId`, por lo que una edición local sin conflicto de esa familia quedaría pendiente hasta su próxima sincronización.
- **Propuesta mínima:** Precisar en `HANDOFF.md:17` que «si aún no se había pedido, no se hace» se refiere al escritorio (y al cambio de sesión en ambos clientes), mientras que en Android, si solo cambia la familia, la lista se termina en la primera sin abrirse ni avisar en la otra.

### H325 — La captura `dialogo-DARK.png` muestra el diálogo en modo claro y no verifica visualmente el modo oscuro

- **Severidad:** Baja (aplazable)
- **Origen:** Evidencia visual auxiliar de esta tarea (`mutaciones/Arnes.java:70, 80-85`). El código de producto (`WeeklyMenuView.java:594`) llama a `DialogStyler.apply(alert)` igual que el resto de diálogos del escritorio.
- **Ubicación:** `.superpowers/revision-70r2/capturas/dialogo-DARK.png`, `.superpowers/revision-70r2/mutaciones/Arnes.java:70, 80-85`
- **Escenario concreto:**
  1. `Arnes.java:70, 80` abre el diálogo `askAboutExisting` estando en `ThemeMode.LIGHT`, y en las líneas `81-84` cambia a `ThemeMode.DARK` llamando a `ThemeManager.getInstance().applyCurrentTheme(dialog().getScene())` sobre el diálogo ya abierto.
  2. Al inspeccionar las imágenes entregadas, `capturas/dialogo-DARK.png` es visualmente idéntica a `capturas/dialogo-LIGHT.png` (papel claro `#F8F1E3`, kraft `#D6BF97`, texto en tinta oscura y botón verde pizarra `#1F4A3C`), por lo que el modo oscuro del diálogo no queda acreditado por esa captura. (Sin `DialogStyler.java` ni `ThemeManager.java` en `fuentes/`, no se afirma un fallo de producto.)
- **Propuesta mínima:** En futuras capturas del arnés, activar `ThemeMode.DARK` **antes** de abrir el diálogo (o reaplicar `DialogStyler` sobre el diálogo) para verificar visualmente el contraste y los botones en modo oscuro.

---

## Validación ejecutada y no ejecutada

- **Revisado directamente en esta sesión (solo lectura, sin ejecutar comandos ni modificar archivos):**
  - `diff-correccion.patch` completo (`d4924b7..752b2ff`) y `diff-tarea.patch` completo (`f8ecd1f8..752b2ff`), verificando coherencia con `log.txt` y `evidencia.json` (`commit: 752b2ffa9be1d8c055cd640cd33831b2d28b41f9`, perfiles `desktop` y `android` con código de salida `0`).
  - Recuento verificado línea por línea en `tests.txt`:
    - Android: **816** pruebas en 56 clases, 0 omitidas, 0 fallos, 0 errores (+10 respecto a ronda 1).
    - Escritorio: **349** pruebas en 49 clases, 1 omitida (`TokenVaultTest`), 0 fallos, 0 errores (+5 respecto a ronda 1).
  - `scan.txt`: Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 coincidencias no verificadas en ejemplos `example.test` fuera del diff; 0 bloqueantes.
  - `mutaciones/errores.mjs`, `mutaciones/resultados.txt`, `mutaciones/Arnes.java`, `mutaciones/Compra12.java` y `mutaciones/recorridos-compra.txt`: 108/108 mutaciones detectadas por aserciones o tests reales (56 Android + 14 `muta396` + 38 escritorio; 0 marcadas como `SOLO EXCEPCIÓN`; las 6 escapadas en la primera pasada constan cazadas tras completar pruebas) y 95 comprobaciones `BIEN` (0 `MAL`) en los recorridos de escritorio (38 en `Arnes` + 57 en `Compra12`).
  - Inspección visual de `capturas/menu-listo.png`, `capturas/dialogo-LIGHT.png` y `capturas/dialogo-DARK.png` (detectado `H325`).
  - Lectura de archivos completos en `fuentes/`: `WeeklyMenuView.java`, `ShoppingListRepository.java`, `MainWindow.java`, `ShoppingListView.java`, `ApiClient.java`, `AppSession.java`, `MenuRepository.java`, `ShoppingSuggestions.java`, `ShoppingListRepositoryHttpTest.java`, `NotesView.java`, `RecipePicker.java`, `HelpContent.java`, `MenuScreen.kt`, `RecetasViewModel.kt`, `RecetasApp.kt`, `MainSections.kt`, `Repositories.kt`, `SessionStore.kt`, `SessionCallFactory.kt`, `ChatScreen.kt`, `ConversationsScreen.kt`, `RecipeDetailScreen.kt`, `RecipeBookScreen.kt`, `RecipeScreens.kt`, `SharedComposables.kt`, `HelpContent.kt`, `ShoppingListService.java`, `ShoppingListController.java`, `HANDOFF.md`, `CONTINUAR.md`, `DESIGN.md` y `roadmap.md`.
- **No ejecutado ni verificado directamente por este revisor:**
  - Ejecución directa de Gradle, Maven, Semgrep, TruffleHog, `validate-review-ledger.mjs`, arneses JavaFX ni mutaciones (sesión de solo lectura sin comandos).
  - Archivos fuera de `fuentes/` o de `mutaciones/`: `AppContext.java`, `DialogStyler.java`, `ThemeManager.java`, `AuthInterceptor.kt`, `PrivateChatScreen.kt`, las clases auxiliares `Vida.java`/`Cuenta.java`/`Cuenta2.java` y los scripts envoltorio (`/c/tmp/s1-suite.sh`, `/c/tmp/w5-arnes/run2.sh`, `/c/tmp/w8-vida/compra12.sh`), así como los 650 chequeos generales de escritorio cuya salida no viene en este paquete.
  - Verificación visual real del diálogo de escritorio en modo oscuro (`H325`).
  - Pruebas ya declaradas como no realizadas por el implementador: teléfono real, Android 15 o posterior, TalkBack, versión de publicación, instalador del escritorio, servidor de producción y recorrido reciente en emulador (el último es del 24-12, anterior a los últimos arreglos).

**Revisiones pendientes:** ronda 2 de Codex (si aún no se ha cerrado). Por parte de Google Antigravity, veredicto favorable (`APROBADA_CON_RESERVAS`, 0 bloqueantes).
