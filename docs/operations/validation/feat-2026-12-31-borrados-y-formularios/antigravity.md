Commit: 047776c64f2d946190b05ee56af2ed25bcc21a38
Evidencia-SHA256: b06812ce89be0d4f7f40ceae17b081953c0a94133ccf55865c62501c03873bef
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon · xhigh]

**Tarea:** `feat-2026-12-31-borrados-y-formularios` · Ronda 3 de 3.

## Cierre de H303 y verificación de las correcciones de la ronda 3

- **H303 — Cerrado.** `RecetasApp.kt:704` pasa ahora `covered = searchActive || tab != MainTab.RECIPES` a `RecipeList`. Al pasar de la búsqueda abierta sobre «Editar receta» a otro apartado (pulsando la barra inferior o un resultado de otro apartado), la receta que se despide durante los 150 ms de `fadeOut` permanece cubierta, sin volver a pantalla completa ni tocar las barras del sistema. Queda probado fotograma a fotograma en `DetailsAndDialogsTest.kt:430-443` (`alIrseDeLaBusquedaAOtroApartadoNoParpadeanLasBarras`) y vigilado por la mutación `H303 parpadean las barras` (`mutaciones/errores.mjs:88`).
  - Sobre la nota secundaria de orden Z: es correcto no haberla aplicado si `Modifier.covered()` (`RecetasApp.kt:410-413`) no llama a `placeable.place(...)`. Al no colocarse el subárbol, no se dibuja ni intercepta toques delante de `GlobalSearchScreen`, lo que ahora queda comprobado de forma separada de la semántica con el toque por coordenadas sobre «Editar» en `DetailsAndDialogsTest.kt:368-375` y la mutación `R374 tapado pero se toca` (`mutaciones/errores.mjs:92`), que mantiene `clearAndSetSemantics {}` y devuelve solo `placeable.place(0, 0)`.
- **Coherencia con R379–R383:**
  - **R379 y R380:** `RatingForm` (`RecipeScreens.kt:82-104`) vive ahora en `Preparation` (`RecipeDetailScreen.kt:132`, recordado por `selectedRecipe?.id` en `RecipeBookScreen.kt:106`), fuera del elemento de `LazyColumn`. `form.fill(mine)` (`RecipeScreens.kt:99-101`, invocado desde `LaunchedEffect(myRating)` en `RecipeScreens.kt:117`) solo copia la valoración llegada tarde si el formulario está abierto sin estrellas ni comentario; al confirmar el borrado de la valoración, `form.close()` (`RecipeScreens.kt:124`) cierra también el formulario abierto. Probado con el detalle real de una receta de 40 pasos (`DetailsAndDialogsTest.kt:651-690, 746-753`).
  - **R381:** `RecipeBookScreen.kt:166` pasa `covered = covered || (selectedRecipe != null && selectedRecipe != currentRecipe)` a `RecipeDetail`, de modo que al saltar de una receta a otra desde la búsqueda la saliente libera `BehindSystemBars` en el mismo ciclo en que entra la nueva (`onForgotten` antes de `onRemembered`) y no restaura después el color ni los márgenes sobre ella (`DetailsAndDialogsTest.kt:413-427`).
  - **R382:** `Sending.leave` (`SharedComposables.kt:167`) enlaza `viewModel::showMessage` (`RecetasViewModel.kt:712-714`) en `onDispose` tanto en el cambio de nombre del perfil (`ProfileScreen.kt:102`) como en la valoración (`RecipeBookScreen.kt:107`), evitando duplicar el aviso cuando el formulario sigue visible (`DetailsAndDialogsTest.kt:692-720`). Queda un caso límite menor cuando el fallo llega mientras la persona sigue en la receta pero lejos de las valoraciones y sale después sin volver a mirarlas (ver **H304**), y una asimetría menor si cambia de cuenta o familia durante el envío (ver **H305**).
  - **R383:** `HANDOFF.md:27` deja constancia honesta de que `elMotivoDeAntesSeVaAlVolverAEnviar` ya pasaba sobre `dff8166` porque vigila una línea anterior (`problem = null`).

---

## Dictamen sobre la experiencia al valorar, el rango completo y la documentación

### Qué entiende la persona al valorar

- **Con mala conexión:** si abre una receta y pulsa «Añadir valoración» antes de que lleguen las valoraciones:
  - Si todavía no ha elegido estrellas ni escrito nada cuando llega su valoración anterior, el formulario se rellena con ella y pasa a «Editar valoración», evitando reescribirla.
  - Si ya ha puesto estrellas o escrito un comentario —o ya ha pulsado «Guardar»—, la llegada tardía de la valoración anterior no borra su borrador ni reinicia el envío. Encima aparece «Tu valoración» con «Editar» y «Eliminar» deshabilitados mientras envía, y el título del formulario pasa a «Editar valoración». Si el alta falla por duplicada, conserva sus estrellas y su comentario con el aviso junto al botón, y al pulsar «Guardar» de nuevo envía `myRating?.id` para actualizar en lugar de crear otra.
- **Al desplazarse mientras se envía:** al subir hacia los ingredientes o la portada (o al entrar en modo cocina) y volver al final de la receta, el formulario sigue abierto con lo escrito, mostrando «Enviando…» con todos los controles bloqueados si la petición continúa en vuelo, o el motivo del error junto al botón si ya falló, sin permitir un envío duplicado.
- **Al salir antes de la respuesta:** si sale de la receta (o de Perfil tras guardar el nombre) antes de que el servidor responda, el éxito sigue anunciándose como siempre y el fallo ya no desaparece: aparece una sola vez en el aviso general (`showMessage`). Solo queda el caso límite descrito en **H304** si el fallo se produce mientras el formulario está fuera de pantalla antes de salir.

### Rango completo (`e0291bd..047776c`)

- **Aislamiento familiar y seguridad:** solo cambia Android (`ui/` y sus pruebas) y documentación; no hay cambios de servidor, migraciones, contratos, dependencias, firma ni CI. No se introducen fugas entre familias ni regresiones de autorización: `GlobalSearchScreen` trabaja sobre listas filtradas con `collectOf(activeFamilyId, ...)`, las selecciones y diálogos de Compra se cierran al perder `canEdit` (`R349`), `FormOwner` protege las altas en despensa, notas y recetas, la invitación mantiene la anti-enumeración tanto en éxito como en error (`H295`), y `LocalUnfinished` aísla los formularios por instancia de `RecetasApp` (`R378`). La única asimetría de sesión/familia observada es **H305** (Baja, solo un mensaje genérico sin datos).
- **Usabilidad, accesibilidad y letra grande:** los cinco borrados confirman antes y devuelven la tarjeta deslizada al cancelar; la búsqueda abre cualquier resultado aunque esté filtrado, recibe el foco al abrirse, oculta y bloquea el apartado inferior desde la consulta vacía o de una letra y conserva lo abierto al volver; `LeaveFormOnBack` protege los formularios a medias ante cambio de apartado, perfil y búsqueda (`H288`); `PlanScreen` conserva lista y borrador al mirar el Menú (`R329`); `EditDialog` conserva lo añadido mientras guarda y responde aunque la cola de avisos esté llena (`R336`, `R373`, `R377`); `ProfileScreen` evita aperturas tardías de chat sobre trabajo en curso o tras salir (`R337`, `R376`); y todos los formularios con motivo local tienen desplazamiento y región viva cortés (`H150`, `H152`, `H298`, `H299`).

### Coherencia de `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md`

Los tres documentos describen con exactitud lo que hace el código en `047776c`:
- `docs/roadmap.md:24` recoge el sprint 3.2 con nivel **H** y un alcance fiel a lo implementado.
- `CONTINUAR.md:7609-7620` refleja con precisión todas las capacidades, añade el comportamiento de la ronda 3 (aviso al salir del perfil o de la receta y conservación al desplazar), distingue lo que ya existía de lo nuevo y declara sin adornos lo no mirado en emulador, móvil real, TalkBack ni Android 15+.
- `HANDOFF.md:1-46` coincide con los commits (`e0291bd..047776c`), las cifras exactas de validación (`753` pruebas, `0` fallos, `110/110` mutaciones, escaneo `OK`), la aclaración de `R383`, los residuos reales y el alcance pendiente de verificación manual.

---

## Hallazgos

### H304 — Baja · Si la valoración falla mientras la persona sigue en la receta lejos del formulario y luego sale sin volver abajo, el fallo no llega a avisarse
- **Origen:** **Introducido por este cambio** (ronda 3: combinación de `RatingForm` en `Preparation` con `Sending.leave` solo para errores posteriores a `onDispose`).
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/SharedComposables.kt:164-174`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeBookScreen.kt:106-107`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:294-305` (y, de forma mucho más estrecha, la ventana de 150 ms de `fadeOut` al cambiar de pestaña desde `ProfileScreen.kt:101-102` en `RecetasApp.kt:685-692`).
- **Escenario concreto:**
  1. La persona abre una receta larga, baja hasta «Valoraciones», escribe su valoración y pulsa «Guardar» (aparece «Enviando…»).
  2. Antes de que conteste el servidor, sube al principio de la receta (de modo que `RatingsSection` sale de composición en `LazyColumn`) —o entra en el modo cocina (`CookingScreen`) o en «Editar receta» (`RecipeForm`)—.
  3. El servidor responde con error mientras sigue dentro de esa receta. `Sending.send` ejecuta `{ inProgress = false; problem = it; tell?.invoke(it) }`, pero `tell` sigue siendo `null` porque `DisposableEffect(preparation)` aún no se ha desmontado, y `FormProblem` no está compuesto (no hay aviso visible ni región viva; en cambio, si triunfa, `submitRating` sí muestra el aviso global «Valoración guardada»).
  4. Acto seguido, la persona sale de la receta (flecha volver, «Atrás» o guardar la edición) sin haber bajado de nuevo a «Valoraciones». `DisposableEffect(preparation)` ejecuta entonces `leave(viewModel::showMessage)`, pero `leave` solo guarda `this.tell = tell` y ya no dispara nada para el error que llegó antes. La persona abandona la receta sin saber que su valoración falló.
- **Propuesta mínima:** Llevar en `Sending` una marca `private var shown = false` (a `false` en cada error y a `true` desde un `LaunchedEffect(problem)` cuando `FormProblem` muestra ese error); si `leave(tell)` se ejecuta con `problem != null && !shown`, llamar una vez a `tell(problem)` y marcar `shown = true`. Así no se duplica ningún aviso cuando el error sí se vio ni al subir y bajar dentro de la misma receta, pero tampoco se calla si se sale sin haberlo visto.

### H305 — Baja · El fallo de `submitRating` no comprueba cambio de cuenta ni de familia antes de enrutarse al aviso global
- **Origen:** **Introducido por este cambio** en su efecto visible (la ausencia de guarda en `.onFailure` es anterior, pero `RecipeBookScreen.kt:107` conecta ahora ese fallo con `viewModel::showMessage` al desmontarse `preparation` cuando cambia la familia o se cierra sesión).
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:1284-1307`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeBookScreen.kt:106-107`.
- **Escenario concreto:**
  1. La persona A envía una valoración con la red lenta.
  2. Antes de que llegue el error, cierra sesión y otra persona B entra en el mismo dispositivo (o la familia activa cambia automáticamente por expulsión). `preparation` se desmonta y registra `sending.leave(viewModel::showMessage)`.
  3. Llega el fallo de la petición anterior: mientras `.onSuccess` (`RecetasViewModel.kt:1296`) descarta la respuesta si `!isActive(familyId) || account() != account`, `.onFailure` (`RecetasViewModel.kt:1306`) llama a `onError("No se pudo guardar la valoración")` sin comprobar `account()`, haciendo saltar el aviso global sobre la sesión de B (o sobre otra familia). No expone ningún dato privado (es un literal genérico), pero resulta incoherente con `.onSuccess` y puede confundir a quien acaba de entrar. *(En `updateDisplayName` ocurre algo análogo con el cambio de cuenta, pero ya era anterior al rango y está previsto en el sprint 6.2 según `docs/roadmap.md:72`.)*
- **Propuesta mínima:** En `RecetasViewModel.kt:1306`, comprobar al menos `if (account() == account)` (o `if (isActive(familyId) && account() == account)` para ser simétrico con `.onSuccess`) antes de llamar a `onError(...)`.

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** **nada.** No hay hallazgos bloqueantes, altos ni medios abiertos.
- **Puede ir a una tarea posterior (y comprobación manual antes de publicar):**
  - **H304** (aviso en `Sending.leave` si el error llegó con el formulario fuera de pantalla y se salió sin verlo).
  - **H305** (guarda de cuenta/familia en `.onFailure` de `submitRating`, encajable en el sprint 6.2 junto al resto de respuestas tardías entre sesiones).
  - Comprobación manual antes de publicar versión en teléfono real, con **TalkBack** (exploración táctil sobre `GlobalSearchScreen` con `Modifier.covered()` y lectura de `FormProblem`), en Android 15 o posterior y en compilación `release`.

---

## Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w32/.superpowers/revision-68r3/`, sin modificar archivos, sin ejecutar comandos y sin lanzar subagentes):**
  - `encargo-antigravity.md`, `ronda2-codex.md`, `ronda2-antigravity.md`, `diff-correccion.patch` (`23e5840..047776c`), `diff-tarea.patch` (`e0291bdd9b3b0b02593c86b65c30682bd1779d4b..047776c64f2d946190b05ee56af2ed25bcc21a38`), `log.txt`, `tests.txt` (753 pruebas Android en 54 clases, 0 omitidas, 0 fallos o errores), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 0 verificados, 3 URI de ejemplo no verificadas fuera del cambio; salida OK), `evidencia.json` (`commit` `047776c64f2d946190b05ee56af2ed25bcc21a38`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`), `mutaciones/errores.mjs` y `mutaciones/resultados.txt` (110 de 110 mutaciones cazadas).
  - Lectura completa de las fuentes implicadas en `fuentes/`: `RecetasApp.kt`, `GlobalSearchScreen.kt`, `SharedComposables.kt`, `RecipeBookScreen.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `RecipeScreens.kt`, `CookingScreen.kt`, `ProfileScreen.kt`, `NotesScreens.kt`, `StockScreens.kt`, `ShoppingEditors.kt`, `MainSections.kt`, `ChatScreen.kt`, `PrivateChatScreen.kt`, `ChatSheet.kt`, `MainActivity.kt`, las secciones relevantes de `RecetasViewModel.kt`, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`.
- **No ejecutado ni verificado directamente por este agente:**
  - No se ejecutaron Gradle, compilaciones, pruebas, piloto oficial, mutaciones ni escáneres (revisión en modo solo lectura sin ejecución de comandos); las salidas verificadas son las aportadas en la carpeta del encargo.
  - `owasp-compliance-checker` no está disponible entre las skills de este entorno; la revisión de seguridad y aislamiento familiar se ha hecho por inspección directa del diff y de las fuentes, sin declarar conformidad automática de ese comprobador.
  - Según consta en `HANDOFF.md` y `CONTINUAR.md`, no probado en teléfono real, con TalkBack, en Android 15 o posterior ni en compilación `release`; el recorrido en emulador (Android 13) es del 24-12 y anterior a la unión con el 3.1, H288, R329, R336, R337, R349 y las correcciones de revisión.

**Revisiones pendientes:** la ronda 3 de Codex; con su veredicto favorable y el gate en verde, puede abrirse la PR e integrarse conforme a la autorización vigente.
