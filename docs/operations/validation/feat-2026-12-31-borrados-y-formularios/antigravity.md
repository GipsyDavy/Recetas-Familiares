Commit: 23e58409dd9f686909f2dbeb9f4aa90eb4ea2f24
Evidencia-SHA256: a323b541948a4bc88f10a23d0b76e1869ab16eef5be1c70d7ddc7110ed72ea47
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
[Modelo recomendado: gemini-4-neon · xhigh]

## Cierre de hallazgos de la ronda 1 (H295–H302)

Todos los hallazgos de la ronda 1 quedan **cerrados**:

- **H295 — Cerrado.** `RecetasViewModel.kt:744` cambia el error al invitar por *«No se ha podido invitar. Revisa el correo y la conexión. Solo puede invitar quien administra la familia.»*, sin filtrar si existe la cuenta ni confundir fallos de red o de formato; `ProfileScreen.kt:1277` añade `supportingText = { Text("Tiene que tener ya una cuenta") }` en `InviteMemberDialog`, y `RecetasViewModelTest.kt:733` fija el literal.
- **H296 — Cerrado** (con un parpadeo visual menor al cambiar a otro apartado desde ese estado: ver **H303**). `RecipeBookScreen.kt:109` (`!covered`) y `RecipeDetailScreen.kt:212` (`if (!covered) BehindSystemBars(...)`) impiden que la receta tapada pase a pantalla completa o quite las barras mientras `searchActive` es verdadero. Cubierto en `DetailsAndDialogsTest.kt:378-400` (`buscarDesdeUnaRecetaQueSeEditaConservaLasBarras`).
- **H297 — Cerrado.** `RecetasApp.kt:410-413, 669-686, 756` y `GlobalSearchScreen.kt:35, 92-100` mantienen montado el apartado debajo mediante `Modifier.covered()` desde el primer momento (mostrando *«Escribe al menos dos letras»* con menos de dos caracteres) y dejan `BackHandler(onBack = ::closeSearch)` al final. Ya no se pueden abrir formularios por debajo ni se destruye la nota, el producto, la lista o la receta abierta al escribir dos o más letras. Cubierto en `DetailsAndDialogsTest.kt:356-376` (`buscarNoCierraLoQueHabiaAbierto`).
- **H298 — Cerrado.** `Sending.send` (`SharedComposables.kt:166`) ignora un segundo toque con `if (inProgress) return`; los seis formularios con `Sending` deshabilitan campos, desplegables, estrellas, «Editar nombre» y «Editar»/«Eliminar» de valoración durante el envío (`ProfileScreen.kt:310, 329, 689, 955, 964, 972, 978, 1007, 1187, 1275, 1284, 1290`, `RecipeScreens.kt:111-114, 123-126, 231-236`); y `FormProblem` (`SharedComposables.kt:173-189`) muestra *«Enviando…»* en `onSurfaceVariant` con `BringIntoViewRequester` y `LiveRegionMode.Polite`.
- **H299 — Cerrado.** Los cuatro diálogos del perfil (`CreateFamilyDialog`, `EditMemberDialog`, `VerifyEmailCodeDialog`, `InviteMemberDialog`) incorporan `Modifier.verticalScroll(rememberScrollState())` (`ProfileScreen.kt:684, 950, 1183, 1270`). Cubierto por `staysOpen` (`VerticalScrollAxisRange`, `DetailsAndDialogsTest.kt:636`) y `elMotivoSeVeAunqueElDialogoNoQuepa` a `w320dp-h470dp` y `fontScale = 1.5f` (`DetailsAndDialogsTest.kt:475-490`).
- **H300 — Cerrado.** `CONTINUAR.md:7613-7620` retira la línea de `BehindSystemBars` ya integrada en `main`, aclara que cerrar la búsqueda al cambiar de apartado y la dificultad en español ya existían y ahora tienen prueba, y tanto `CONTINUAR.md:7620` como `HANDOFF.md:32` enumeran `H288, R329, R336, R337, R349` y lo corregido en la revisión entre lo que no pasó por el emulador el 24-12.
- **H301 — Cerrado.** `EditDialog` (`ChatSheet.kt:534-543, 560`) añade `if (saving) return` y compara contra `stored` (lo último guardado), permitiendo volver al texto original tras un guardado intermedio (`ChatSheetScreenTest.kt:214-231`).
- **H302 — Cerrado.** `RecetasApp.kt:167-170` provee `LocalUnfinished provides remember { Unfinished() }` por instancia raíz (`FamilyChangeScreenTest.kt:526-546`); `ProfileScreen.kt:199` resguarda `val familyId = activeFamilyId ?: return@let` antes de abrir `EditMemberDialog`; y `NotesScreens.kt` elimina las dos importaciones duplicadas.

*(Coherencia con las correcciones de R373–R376: `editPrivateMessage` y `editChatMessage` llaman a `onEnd` antes de `_userMessage.emit` en ambos desenlaces y se prueban con colector suspendido y búfer lleno; `ProfileScreen` invalida `stillWanted` al salir de composición con `left` en `DisposableEffect(Unit)`, probado esperando a que termine la transición.)*

---

## Dictamen sobre la experiencia de la persona y el rango completo

### Qué entiende la persona en los cuatro momentos

- **Al buscar con algo abierto:** si hay un formulario con cambios (`RecipeForm`, `NoteForm`, `StockForm`), pulsar «Buscar en todo» pregunta *«¿Salir sin guardar?»* antes de perderlo (y si una receta se está guardando, ignora la pulsación). Al abrirse la búsqueda, el cursor entra directamente en la caja y la pantalla de detrás queda oculta y bloqueada; con menos de dos letras aparece *«Escribe al menos dos letras»*, de modo que la persona entiende que está buscando y no puede pulsar nada por debajo por accidente. Al venir de «Editar receta», se conservan la barra superior y la inferior.
- **Al enviar:** en los seis formularios con espera (perfil y valoración), todos los controles quedan deshabilitados, el diálogo no se cierra al tocar fuera ni con «Atrás», un segundo toque no duplica la petición y junto a los botones aparece *«Enviando…»* en tono neutro, desplazado a la vista y anunciado de forma cortés (`LiveRegionMode.Polite`).
- **Al fallar:** el formulario sigue abierto con lo escrito, los controles vuelven a habilitarse y *«Enviando…»* pasa al motivo del fallo en color de error justo encima de los botones, desplazado automáticamente a la vista aunque el diálogo no quepa entero en pantallas bajas o con la letra a 1,5. En `StockForm` y `NoteForm`, el aviso único desaparece en cuanto se edita un campo. En `InviteMemberDialog`, el texto de ayuda avisa desde el principio de que hace falta cuenta y el error cubre red, formato y permisos sin revelar si el correo está registrado. En `EditDialog` (chats), el error no bloquea «Guardar» aunque el colector de avisos de la pantalla principal esté ocupado.
- **Al volver:** cerrar la búsqueda o pulsar «Atrás» devuelve intacto lo que había debajo (nota, producto, lista de la compra con su borrador o detalle de receta, que recupera su pantalla completa) sin deshacer el detalle con el primer «Atrás»; un segundo «Atrás» vuelve al listado. Al elegir un resultado se abre su ficha aunque un filtro local lo ocultara. Al salir de Perfil y volver, un chat pedido antes y retrasado ya no se abre por encima de lo nuevo.

### Rango completo (`e0291bd..23e5840`): riesgo, textos, accesibilidad, letra grande y documentación

- **Aislamiento familiar y seguridad:** no se observan fugas entre familias ni regresiones de autorización. Las vistas filtran con `collectOf(activeFamilyId, ...)`, las selecciones y diálogos ligados a familia o permiso (`canEdit` en Compra) se reinician con la clave adecuada, `FormOwner` protege las altas de notas, productos y recetas y el mensaje de invitación respeta la no enumeración de cuentas.
- **Textos, accesibilidad y letra grande:** redacción clara, en español natural, sin errores técnicos crudos. `FormProblem` unifica los avisos de `StockForm` en una única región viva, `StockForm` y los cuatro diálogos de perfil tienen desplazamiento vertical, y los botones deshabilitados de valoración («Eliminar») pierden el color rojo activo para reflejar su estado. Queda pendiente la comprobación real con TalkBack (especialmente en `Modifier.covered()`, ver nota en **H303**).
- **Documentación (`HANDOFF.md`, `CONTINUAR.md`, `docs/roadmap.md`):** los tres documentos coinciden con lo que hace el código, reflejan el nivel H en `roadmap.md:24`, recogen los residuos reales en `HANDOFF.md:30` y declaran con precisión lo probado solo con pruebas y lo no mirado en emulador, móvil real, TalkBack, Android 15+ ni compilación release.

---

## Hallazgos

### H303 — Baja · Parpadeo de 150 ms de pantalla completa y barras del sistema al cambiar de apartado desde la búsqueda abierta sobre «Editar receta»
- **Origen:** **Introducido por este cambio** (ronda 2: `covered = searchActive` junto con mantener `RecipeList` montado bajo `AnimatedContent`).
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:624-628, 677-681, 685-705`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeBookScreen.kt:109-113`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeDetailScreen.kt:212`.
- **Escenario concreto:** La persona abre una receta (`selectedRecipe != null`), pulsa «Más opciones → Editar», abre «Buscar en todo» (dejando la edición, por lo que `RecipeDetail` queda montado debajo con `covered = true` y `fullScreen = false`) y, en vez de cerrar la búsqueda, pulsa otra pestaña en la barra inferior (p. ej. «Despensa») o un resultado de otro apartado (un producto o una nota). `closeSearch()` pone `searchActive = false` a la vez que `tab` cambia, pero `AnimatedContent` mantiene compuesto el apartado `MainTab.RECIPES` saliente durante los 150 ms de `fadeOut(tween(150))`. Al recibir `covered = false`, `RecipeList` activa `fullScreen = true` y `RecipeDetail` entra en `BehindSystemBars`, ocultando un instante las barras superior e inferior y cambiando el color de la barra de estado hasta que `RecipeList` termina de salir y ejecuta `onDispose`. No pierde datos ni deja estado roto.
- **Propuesta mínima:** Pasar `covered = searchActive || tab != MainTab.RECIPES` en `RecetasApp.kt:704` para que un `RecipeList` saliente no entre en pantalla completa durante la transición. *(Como higiene defensiva adicional, que conviene comprobar también al probar con TalkBack, colocar `Box(if (searchActive) Modifier.covered() else Modifier)` antes de `if (searchActive) GlobalSearchScreen(...)` en `RecetasApp.kt:669-685` asegura que el contenedor tapado quede detrás de la búsqueda también en orden Z.)*

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** **nada.** No quedan hallazgos bloqueantes, altos ni medios abiertos.
- **Puede ir a una tarea posterior (y lista de comprobación antes de publicar):**
  - **H303** (`covered = searchActive || tab != MainTab.RECIPES` y orden Z de `Box(Modifier.covered())` respecto a `GlobalSearchScreen`).
  - La comprobación manual pendiente antes de sacar versión en dispositivo real, con **TalkBack** (verificando en particular la exploración táctil sobre `GlobalSearchScreen` con `Modifier.covered()` y la lectura de `FormProblem`), en Android 15+ y en compilación `release`.

---

## Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w32/.superpowers/revision-68r2/`, sin modificar archivos, sin comandos y sin subagentes):**
  - `diff-correccion.patch` (cambios desde `dff8166` hasta `23e5840`), `diff-tarea.patch` (rango completo `e0291bdd9b3b0b02593c86b65c30682bd1779d4b..23e58409dd9f686909f2dbeb9f4aa90eb4ea2f24`), informes de ronda 1 (`ronda1-antigravity.md`, `ronda1-codex.md`), historial (`log.txt`), resultados de pruebas (`tests.txt`: 745 pruebas Android en 54 clases, 0 omitidas, 0 fallos), escaneo (`scan.txt`: Semgrep 0 hallazgos, TruffleHog 3 URI de prueba/documentación no verificadas, salida OK), `evidencia.json` (`commit` `23e58409dd9f686909f2dbeb9f4aa90eb4ea2f24`, perfil `android`, `exit_code: 0`) y los archivos completos en `fuentes/` (`RecetasApp.kt`, `GlobalSearchScreen.kt`, `SharedComposables.kt`, `RecipeBookScreen.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `RecipeScreens.kt`, `CookingScreen.kt`, `ProfileScreen.kt`, `NotesScreens.kt`, `StockScreens.kt`, `ShoppingEditors.kt`, `MainSections.kt`, `ChatScreen.kt`, `PrivateChatScreen.kt`, `ChatSheet.kt`, `RecetasViewModel.kt`, `MainActivity.kt`, `DetailsAndDialogsTest.kt`, `FamilyChangeScreenTest.kt`, `ChatSheetScreenTest.kt`, `FamilyInViewTest.kt`, `CookingStepsTest.kt`, `NewItemFormsRenderTest.kt`, `HANDOFF.md`, `CONTINUAR.md`, `roadmap.md`).
- **No ejecutado ni verificado directamente por este agente:**
  - No se ejecutaron Gradle, compilaciones, pruebas ni escaneos de seguridad (revisión estrictamente en solo lectura).
  - No se leyeron los archivos dentro de `mutaciones/` (el encargo no lista sus nombres de archivo y no se ejecutan comandos para listar directorios), por lo que el resultado «98 de 98 errores a propósito detectados» consta por declaración en el encargo y `HANDOFF.md`.
  - Según lo declarado en `HANDOFF.md` y `CONTINUAR.md`, no se ha probado en móvil real, con TalkBack, en Android 15 o posterior ni en compilación `release`; el recorrido en emulador (Android 13) es del 24-12, anterior a la unión con el 3.1, H288, R329, R336, R337, R349 y los cambios de esta ronda.

**Revisiones pendientes:** la ronda 2 de Codex; con su veredicto favorable y el gate en verde, puede abrirse la PR e integrarse conforme a la autorización vigente.
