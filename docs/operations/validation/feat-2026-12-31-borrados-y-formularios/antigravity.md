Commit: dff8166ef89dd30ddbdf5d3844ad64bbb2107a20
Evidencia-SHA256: 0c088575cebd7acde27e62b5dd2e8c33ef32d79c6b245de657c880f3d7a9571d
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon · xhigh]

## Dictamen general (diseño y riesgo)

La base del sprint 3.2 está bien orientada para el uso real de una familia:

- **Borrar (`ConfirmDelete`):** receta, foto, valoración, producto de despensa y nota piden confirmación antes de borrar, explican el alcance («para toda la familia», «tus estrellas y tu comentario») y devuelven la tarjeta a su sitio al cancelar tras deslizar (`val swiped = ...` antes de poner el estado a `null`). No se observan huecos de aislamiento entre familias.
- **Búsqueda:** abrir un resultado pulsado funciona aunque un filtro lo oculte en su lista (`RecipeList`, `StockList`, `NotesScreen`), al abrirla toma el foco y cambiar de apartado la cierra. Hay, sin embargo, un fallo de disposición introducido al abrir búsqueda desde «Editar receta» (**H296**) y un desajuste entre código y documentación cuando se escriben dos o más letras y se pulsa «Atrás» (**H297**).
- **Formularios y no perder lo escrito:** H150/H152 (un único aviso `LiveRegionMode.Polite` junto al botón y scroll en `StockForm`), R329 (`SaveableStateProvider` en `PlanScreen` y clave por `listId` en `ShoppingAddBar`), R336 (`EditDialog` conserva texto añadido), R337 (`busy` en `ProfileScreen` + `searchActive`/`showThemePicker` en `MainShell`), R349 (cierre de diálogos y hojas de Compra al perder `canEdit`) y la idea general de H288 (`LeaveFormOnBack` + `LocalUnfinished`) están bien resueltos. Quedan huecos concretos en el nuevo `Sending` (**H298**), en el scroll de los diálogos de perfil con `FormProblem` (**H299**) y un caso límite en `EditDialog` (**H301**).
- **Textos (e invitación en especial):** el texto de éxito al invitar (`RecetasViewModel.kt:750`, «Si ese correo ya tiene cuenta, la persona está ahora en la familia») es honesto, no filtra si existe la cuenta y no culpa a nadie; `submitRating` deja de mostrar mensajes técnicos crudos de excepciones (`RecetasViewModel.kt:1302`). Sin embargo, el texto de **error** de `inviteMember` justo encima (`RecetasViewModel.kt:744`) contradice esa misma decisión diciendo «usuario no encontrado o sin permisos» (**H295**).
- **R371 (aceptable):** cerrar R371 manteniendo en memoria los pasos que tenía quien cocina si otra persona elimina todos los pasos de la receta es **aceptable y la mejor decisión de producto**. Evita vaciar la pizarra o perder un temporizador en marcha a mitad de un plato, no persiste ni resucita pasos borrados y no compromete el aislamiento familiar porque `selectedRecipe` y `cookingMode` llevan `activeFamilyId` como clave (`RecipeBookScreen.kt:90, 95`).
- **R372 (correcto):** `CookingStepsTest.kt:251-279` mezcla ya los tres textos (`A`, `B`, `N`) en `after` sin duplicados (1.870.176 casos exactos) y el comentario describe con exactitud lo que cubre y sus límites.
- **Documentación (`HANDOFF.md`, `CONTINUAR.md`, `roadmap.md`):** `roadmap.md:24` refleja bien el alcance y el paso a nivel H. `CONTINUAR.md` y `HANDOFF.md` tienen imprecisiones puntuales respecto al diff real (**H297**, **H300**).

---

## Hallazgos

### H295 — Media · Mensaje de error al invitar contradice la no enumeración y confunde ante fallos de red o correo mal escrito
- **Origen:** Texto anterior, pero **expuesto y fijado por este cambio** al rehacer `inviteMember` para no revelar si el correo tiene cuenta, mover este error a `FormProblem` dentro de `InviteMemberDialog` y bloquear el literal en una prueba nueva.
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:744` (junto a `749-750`), `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ProfileScreen.kt:1308`, `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModelTest.kt:733`.
- **Escenario concreto:** Un administrador abre «Invitar miembro», escribe un correo mal formado sin `@` (`ProfileScreen.kt:1308` solo exige `inviteEmail.isNotBlank()`) o pulsa «Invitar» sin conexión o con un 500 del servidor. Como `catch (_: Exception)` captura cualquier fallo, el diálogo enseña junto al botón: `No se pudo invitar: usuario no encontrado o sin permisos`. Contradice directamente el comentario de `RecetasViewModel.kt:749` («El servidor no dice si ese correo tiene cuenta») y hace creer al usuario que el familiar no está registrado o que ha perdido permisos cuando el fallo es de red o de formato.
- **Propuesta mínima:** Sustituir `RecetasViewModel.kt:744` por un mensaje veraz que no mencione «usuario no encontrado» (p. ej., distinguir 403 «Solo quien administra la familia puede invitar» y 400 «Revisa el correo introducido», con respaldo «No se pudo enviar la invitación. Revisa el correo y tu conexión.»; o un mensaje neutro único sin «usuario no encontrado») y actualizar `RecetasViewModelTest.kt:733`. Opcionalmente (no bloqueante), añadir en `InviteMemberDialog` una frase breve aclarando que la persona debe tener ya una cuenta creada, porque «Invitar» puede sugerir envío de correo de alta.

### H296 — Media · Abrir la búsqueda desde «Editar receta» activa `recipeFullScreen` debajo de la barra de búsqueda
- **Origen:** **Introducido por este cambio** (H288: `unfinished.leave { searchActive = true }` cierra `editingRecipe` al abrir la búsqueda).
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:573`, `602`, `681`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeBookScreen.kt:108-112`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:142`, `205`.
- **Escenario concreto:** La persona abre una receta (`selectedRecipe != null`), pulsa «Más opciones → Editar» (`editingRecipe != null`, por lo que `fullScreen` pasa a `false` y vuelven a aparecer la barra superior con lupa y la barra inferior) y pulsa «Buscar en todo» (sin cambios o confirmando «Salir sin guardar»). `onLeave()` pone `editingRecipe = null` y `searchActive` pasa a `true`. Al instante, `RecipeBookScreen.kt:108` evalúa `fullScreen = true` (`selectedRecipe != null && editingRecipe == null && !showCreateForm`) y avisa `onFullScreen(true)`. Mientras haya menos de dos letras escritas en la búsqueda:
  1. `RecetasApp.kt:602` (`if (!recipeFullScreen)`) oculta la barra de navegación inferior;
  2. `RecetasApp.kt:681` (`if (recipeFullScreen) Modifier else Modifier.padding(padding)`) quita el margen superior de `Scaffold`, de modo que `RecipeDetail` (con su `HeroBar`) se dibuja **detrás** de la `TopAppBar` de búsqueda, mientras `BehindSystemBars` (`RecipeDetailScreen.kt:142`) desactiva `decorFitsSystemWindows`;
  3. al escribir la segunda letra, `GlobalSearchScreen` sustituye a `RecipeList`, la barra inferior reaparece de golpe y `selectedRecipe` se pierde.
- **Propuesta mínima:** No activar el modo a pantalla completa (ni `BehindSystemBars`) mientras `searchActive` sea `true`, o tratar la búsqueda activa como capa independiente que no deje `RecipeDetail` en pantalla completa detrás (ver también **H297**). Añadir una prueba en `DetailsAndDialogsTest` abriendo «Buscar en todo» desde «Editar receta».

### H297 — Media · Escribir dos o más letras en la búsqueda destruye la nota, producto o receta que había debajo, en contra de lo que dicen `HANDOFF.md` y `CONTINUAR.md`
- **Origen:** El `if/else` de `RecetasApp.kt:658` es **anterior**, pero este cambio reordena el `BackHandler` (`RecetasApp.kt:742`) y declara en `HANDOFF.md:14` y `CONTINUAR.md:7616` que «Atrás» cierra la búsqueda antes que la nota o la receta que haya debajo.
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:658-671`, `742`; `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/DetailsAndDialogsTest.kt:350-364`; `HANDOFF.md:14`; `CONTINUAR.md:7616`.
- **Escenario concreto:** La persona está leyendo una nota (`NoteDetail`) o un producto (`StockDetail`), pulsa «Buscar en todo», escribe `"ar"` (2 o más caracteres, que es cuando aparecen resultados), decide no abrir nada y pulsa «Atrás» (o «Cerrar búsqueda»). Al llegar a 2 caracteres, `RecetasApp.kt:658` desmonta `AnimatedContent`, descartando `selectedNote`/`selectedItem`/`selectedRecipe` y cualquier filtro activo. Al pulsar «Atrás» vuelve al listado general en lugar de a la nota que estaba leyendo. (`DetailsAndDialogsTest.atrasCierraLaBusquedaAntesQueLaNotaDeDebajo` no lo detecta porque pulsa «Atrás» con la caja vacía.) Además, con menos de 2 caracteres la pantalla de abajo sigue interactiva: si la persona pulsa «Nueva nota» o «Editar» mientras la barra de búsqueda sigue abierta y después teclea 2 letras arriba, el formulario se desmonta sin pasar por `LeaveFormOnBack` y pierde lo escrito.
- **Propuesta mínima:** O bien mantener montada la pantalla subyacente (o su estado en un `SaveableStateHolder`) tapándola con la búsqueda cuando `searchActive` es `true` —lo que resuelve **H296** y **H297** a la vez y evita interactuar con formularios debajo de la búsqueda—, o bien, si se aplaza a una tarea posterior, corregir **H296** y acotar con precisión `HANDOFF.md:14` y `CONTINUAR.md:7616` indicando que al escribir una consulta (≥2 letras) se restablece la pantalla de fondo.

### H298 — Media · `Sending` no evita doble envío rápido, deja editar los campos durante la petición y no da señal de progreso visual ni a TalkBack
- **Origen:** **Introducido por este cambio** (`Sending` es nuevo).
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/SharedComposables.kt:159-170`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ProfileScreen.kt:304`, `320-351`, `680-703`, `945-1039`, `1174-1195`, `1260-1314`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeScreens.kt:110-131`.
- **Escenario concreto:**
  1. **Doble toque rápido:** a diferencia de `RecipeFormScreen.kt:308` (`if (saving) return@Button`) y `RecetasViewModel.kt:1182` (`if (saving) return`), `Sending.send()` (`SharedComposables.kt:165-169`) no tiene guarda `if (inProgress) return`. Dos toques rápidos en «Crear» (`CreateFamilyDialog`) antes de la recomposición pueden disparar dos peticiones y crear dos familias.
  2. **Ediciones durante el envío perdidas en silencio:** en los seis formularios con `Sending` (editar nombre, crear familia, editar miembro, verificar correo, invitar y valorar), los campos y selectores permanecen habilitados mientras `inProgress == true`. En red lenta, si la persona corrige una errata mientras se envía, `onDone()` cierra el formulario y anuncia «Nombre actualizado» / «Valoración guardada» aunque al servidor llegó el texto anterior. Igualmente, en `ProfileScreen.kt:304` el botón lápiz sigue activo durante el envío (reinicia `editName`) y en `RecipeScreens.kt:110-111` «Editar» y «Eliminar» siguen activos sobre la valoración mientras se guarda su edición.
  3. **Sin señal de espera (accesibilidad y UX):** con `inProgress == true`, «Guardar» y «Cancelar» pasan a deshabilitados y `onDismissRequest` ignora el cierre sin ningún texto («Guardando…» / «Enviando…») ni indicador de progreso. Con mala cobertura o TalkBack, el diálogo parece bloqueado.
- **Propuesta mínima:** Añadir `if (inProgress) return` al inicio de `Sending.send`, pasar `enabled = !sending.inProgress` (o `readOnly = sending.inProgress`) a los controles de entrada durante el envío (y deshabilitar el lápiz en `ProfileScreen.kt:304` y «Editar»/«Eliminar» en `RecipeScreens.kt:110-111` mientras `sending.inProgress` o `showForm`), y cambiar la etiqueta del botón principal a «Guardando…» / «Enviando…» (o mostrar un indicador con descripción accesible) mientras `sending.inProgress` sea `true`.

### H299 — Media · Los diálogos de perfil con `FormProblem` no tienen desplazamiento vertical y pueden recortar el motivo en horizontal o con letra grande
- **Origen:** Los diálogos carecían de scroll previamente, pero **este cambio añade `FormProblem` (con `BringIntoViewRequester`) al final de esas columnas no desplazables**.
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ProfileScreen.kt:945-1014` (`EditMemberDialog`), `1260-1299` (`InviteMemberDialog`), `680-690` (`CreateFamilyDialog`), `1174-1184` (`VerifyEmailCodeDialog`); `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/SharedComposables.kt:175-186`.
- **Escenario concreto:** En `EditMemberDialog`, el contenido del `AlertDialog` es un `Column` sin `verticalScroll(rememberScrollState())` que apila hasta 4 campos de texto (Nombre, Email, desplegable Contraseña, Contraseña temporal), el aviso «Mínimo 12 caracteres» y, ahora abajo del todo, `FormProblem(sending.problem)`. En un teléfono apaisado, con el teclado abierto o con la letra grande del sistema, el contenido se recorta y `BringIntoViewRequester.bringIntoView()` no tiene contenedor desplazable donde llevar el error a la vista. Las pruebas actuales (`DetailsAndDialogsTest.kt`) solo usan `w320dp-h470dp` con escala de fuente 1 y sin abrir «Definir temporal».
- **Propuesta mínima:** Añadir `Modifier.verticalScroll(rememberScrollState())` al `Column` de `EditMemberDialog` (y de los otros tres diálogos de perfil) y cubrir al menos `EditMemberDialog` en pantalla baja/letra grande en `DetailsAndDialogsTest`.

### H300 — Baja · `CONTINUAR.md` atribuye al 3.2 un arreglo ya integrado en `main`, y `HANDOFF.md`/`CONTINUAR.md` omiten cambios posteriores al 24-12 en lo no mirado en emulador
- **Origen:** **Introducido por este cambio.**
- **Ubicación:** `CONTINUAR.md:7613`, `7620-7621`; `HANDOFF.md:26`.
- **Escenario concreto:**
  1. `CONTINUAR.md:7620` incluye en la sección del sprint 3.2: «Al volver de una receta, toda la pantalla quedaba más abajo: el margen de las barras se contaba dos veces. Corregido, con prueba, en el commit de las pantallas nuevas.» Ese arreglo (`BehindSystemBars` y `SystemBarsTest`) no está en el rango `e0291bd..dff8166` (ya estaba en `main`), por lo que confunde sobre el alcance real de 3.2.
  2. `CONTINUAR.md:7613` enumera «La dificultad sale en español» y «cambiar de apartado la cierra» como si fueran cambios del 3.2 cuando ya estaban en `main` antes de `e0291bd` (aquí se añadió la prueba y se extrajo `closeSearch()`).
  3. `HANDOFF.md:26` y `CONTINUAR.md:7621` señalan que el recorrido en emulador del 24-12 es anterior a «unirlo con el 3.1 y de H288 y R349», pero también faltan por mencionar R329, R336 y R337 (añadidos tras la revisión de 3.1/Pizarra).
- **Propuesta mínima:** Quitar la línea `CONTINUAR.md:7620` de la sección del 3.2, afinar `7613` (p. ej. indicar que se cubrió con prueba) y citar también R329, R336 y R337 entre lo que no pasó por el emulador el 24-12 en `HANDOFF.md:26` y `CONTINUAR.md:7621`.

### H301 — Baja · En `EditDialog` (R336), volver al texto inicial tras un guardado intermedio deja «Guardar» deshabilitado
- **Origen:** **Introducido por este cambio** (al mantener abierto `EditDialog` tras guardar mientras se escribe más).
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatSheet.kt:531-555`.
- **Escenario concreto:** Un mensaje dice `"Pan"`. La persona lo edita a `"Pan y leche"`, pulsa «Guardar» y mientras se guarda añade `", huevos"`. El servidor guarda `"Pan y leche"` y el diálogo sigue abierto (R336). Si la persona cambia de idea y borra hasta volver a `"Pan"`, el botón «Guardar» queda deshabilitado porque `ChatSheet.kt:554` compara `text != line.body.orEmpty()` contra la copia inicial (`"Pan"`) en lugar de contra lo último guardado (`"Pan y leche"`). Además, `save()` (`ChatSheet.kt:535`) carece de `if (saving) return` frente a doble toque antes de recomponer.
- **Propuesta mínima:** Guardar `var savedText by remember(line.id) { mutableStateOf(line.body.orEmpty()) }`, actualizar `if (saved) savedText = text` en el callback de `onSave`, comparar `text != savedText` en `enabled`, y añadir `if (saving) return` en `save()`.

### H302 — Baja · Higiene defensiva: `LocalUnfinished` sin proveedor en `MainShell`, guarda de `activeFamilyId` en `EditMemberDialog` e imports duplicados
- **Origen:** **Introducido por este cambio.**
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/SharedComposables.kt:219`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:503`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ProfileScreen.kt:199`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/NotesScreens.kt:35-36` (duplicados de `20-21`).
- **Escenario concreto:**
  1. `LocalUnfinished` usa el objeto mutable por defecto de `staticCompositionLocalOf { Unfinished() }` a nivel de proceso porque `MainShell` no lo provee con `CompositionLocalProvider(LocalUnfinished provides remember { Unfinished() })`; si una composición o prueba falla antes del `onDispose`, la referencia persiste para la siguiente.
  2. En `ProfileScreen.kt:199`, `EditMemberDialog` usa `activeFamilyId?.let { ... }` dentro de `onConfirm` sin fallback a `onError` (a diferencia de `InviteMemberDialog` en `ProfileScreen.kt:156` y `submitRating` en `RecetasViewModel.kt:1282`); aunque hoy `memberToEdit` se reinicia con `activeFamilyId`, resguardar `activeFamilyId` fuera como en `InviteMemberDialog` evita que `Sending.inProgress` pueda quedar bloqueado ante cualquier cambio futuro.
  3. `NotesScreens.kt:35-36` duplica `rememberScrollState` y `verticalScroll` (ya importados en `20-21`).
- **Propuesta mínima:** Proveer `LocalUnfinished` en `MainShell`, aplicar el mismo patrón de `InviteMemberDialog` (`activeFamilyId?.let`) en `EditMemberDialog` y eliminar las dos líneas de import duplicadas en `NotesScreens.kt:35-36`.

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar (corregir en ronda 2 de esta tarea):**
  - **H295** (contradicción en el mensaje de error de `inviteMember` frente a la no enumeración y fallos de red/formato).
  - **H296** (`recipeFullScreen` activo detrás de la barra de búsqueda al salir de «Editar receta»).
  - **H298** (guarda de doble toque, bloqueo de edición durante el envío e indicación de progreso en `Sending`).
  - **H299** (`verticalScroll` en `EditMemberDialog` y diálogos de perfil para que `FormProblem` no se recorte en pantallas bajas o con letra grande).
  - **H297** y **H300** (o bien conservar el estado subyacente al teclear ≥2 letras en la búsqueda, o bien acotar con fidelidad `HANDOFF.md` y `CONTINUAR.md`; y eliminar `CONTINUAR.md:7620` de la sección del 3.2).
- **Puede ir a una tarea posterior (no impide aprobar):**
  - **H301** (volver al texto original en `EditDialog` tras un guardado intermedio).
  - **H302** (`CompositionLocalProvider` para `LocalUnfinished`, resguardo defensivo de `activeFamilyId` en `EditMemberDialog`, imports duplicados en `NotesScreens.kt:35-36`) y la nota informativa opcional en `InviteMemberDialog` sobre cuenta previa.

---

## Validación ejecutada y no ejecutada

- **Revisado (solo lectura, sin ejecutar comandos ni modificar archivos):**
  - Diff completo del rango `e0291bdd9b3b0b02593c86b65c30682bd1779d4b..dff8166ef89dd30ddbdf5d3844ad64bbb2107a20` (`diff-tarea.patch`), historial de commits (`log.txt`), resultados de pruebas (`tests.txt`: 735 pruebas de Android, 0 omitidas, 0 fallos), escaneo (`scan.txt`: Semgrep 0 hallazgos, TruffleHog 3 falsos positivos conocidos en tests/documentación), evidencia (`evidencia.json`: `exit_code: 0` sobre `dff8166ef89dd30ddbdf5d3844ad64bbb2107a20`) y todos los archivos fuente y de prueba en `fuentes/` (`ChatScreen.kt`, `ChatSheet.kt`, `CookingScreen.kt`, `GlobalSearchScreen.kt`, `MainSections.kt`, `NotesScreens.kt`, `PrivateChatScreen.kt`, `ProfileScreen.kt`, `RecetasApp.kt`, `RecetasViewModel.kt`, `RecipeBookScreen.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `RecipeScreens.kt`, `SharedComposables.kt`, `ShoppingEditors.kt`, `StockScreens.kt`, `MainActivity.kt`, `BackAndRotationTest.kt`, `ChatSheetScreenTest.kt`, `CookingStepsTest.kt`, `DetailsAndDialogsTest.kt`, `FamilyChangeScreenTest.kt`, `FamilyInViewTest.kt`, `NewItemFormsRenderTest.kt`, `RecetasViewModelTest.kt`, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`).
- **No ejecutado ni verificado directamente por este agente:**
  - No se ejecutaron Gradle, pruebas unitarias ni escaneos de seguridad (revisión estrictamente en solo lectura).
  - No se leyeron los archivos dentro de `mutaciones/` (el encargo no lista sus nombres de archivo y no se ejecutan comandos para listar directorios), por lo que el resultado «65 de 65 errores a propósito detectados» consta únicamente por declaración en `HANDOFF.md` y el encargo.
  - Según lo declarado en `HANDOFF.md` y `CONTINUAR.md`, no está probado en teléfono real, con TalkBack, en Android 15 o posterior ni en compilación `release`; el recorrido en emulador (Android 13) es del 24-12, anterior a la integración con 3.1 y a H288, R329, R336, R337 y R349.
