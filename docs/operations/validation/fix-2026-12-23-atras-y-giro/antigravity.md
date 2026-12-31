Commit: 5a4ec670ab3b3332937fdc7a2b95aedf9445ee42
Evidencia-SHA256: 4644f7f6bc6803eb61d249956dfb213835d6b8bd108347d2b74d22701baf4f8d
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

## 1. Resumen y criterio de cierre (ronda 3 de 3)

- **Qué impide aprobar:** **nada.** No hay hallazgos `Bloqueante`, `Alta` ni `Media`. **H289** queda **cerrado**, y las correcciones a los hallazgos de Codex de la ronda 2 (**R357**, **R358** y **R359**) se comportan como espera una persona y mantienen cerrados todos los hallazgos de la ronda 1 (**H284–H288**, **R351–R356**).
- **Qué puede ir a una tarea posterior (no impide aprobar ni fusionar):**
  - **H290 (`Baja`, documental / límite conocido introducido por la heurística del temporizador):** matiz en `CONTINUAR.md:7603` y `HANDOFF.md:17` sobre el caso en que otro paso sustituye al actual con exactamente los mismos minutos. No requiere cambio de código.
  - **Reserva operativa previa a publicar Android:** repetir en emulador o teléfono real (incluido Android 15+, TalkBack y compilación release) lo corregido en las rondas 2 y 3 antes de sacar versión; fusionar esta tarea en `main` no despliega servidor ni publica versión.
  - **Anteriores a esta tarea (ya en 3.2 o declarados):** pérdida de formularios al cambiar de pestaña o abrir la búsqueda (`H288`), edición de un mensaje ya enviado (`R336`), destrucción del proceso en segundo plano y recreación al cambiar idioma o tamaño de letra.

---

## 2. Dictamen sobre H289, la salida del chat con mensaje en camino y las correcciones de la ronda 3

### H289 — Cerrado, y redacción con mensaje de camino
- `SharedComposables.kt:154-180` añade `detail` y `stay` con valores por defecto intactos para los formularios (`NoteForm`, `StockForm` y `RecipeForm` siguen mostrando «¿Salir sin guardar?», «Se perderán los cambios.» y «Seguir editando»).
- `ChatSheet.kt:187-191` pasa «Salir del chat», «Lo que no se haya enviado se perderá.» y «Seguir escribiendo», lo que genera «¿Salir del chat?» tanto con «Atrás» como con la flecha superior (`ChatSheet.kt:233`).
- **Valoración con un mensaje de camino (R358 + H289):**
  - La redacción funciona bien en los cuatro casos reales:
    1. *Borrador sin enviar:* es cierto que se perderá al salir.
    2. *Envío en curso que acaba llegando* (`viewModelScope` continúa tras cerrar el chat, `RecetasViewModel.kt:1677-1683,1865-1871`): «Salir del chat» ya no insinúa que pulsar el botón anula el envío (a diferencia de «Salir sin enviar»), y como sí se envió, no contradice «Lo que no se haya enviado se perderá.».
    3. *Envío en curso que falla después de salir:* efectivamente no se habrá enviado y el texto no quedará recuperable en la caja.
    4. *Segundo texto escrito mientras viaja el primero* (`ChatSheet.kt:264`, `ChatSheetScreenTest.kt:129-144`): al confirmarse el primero, `draft` no se vacía porque difiere del enviado y la confirmación permanece para proteger el texto nuevo.
  - Cuando el envío se confirma con el diálogo abierto (`draft` pasa a `""`), `nothingToLose` (`asking && typed() == opened`, `SharedComposables.kt:164-167`) retira el diálogo en el mismo fotograma y `LaunchedEffect(nothingToLose)` baja `asking = false`, de modo que volver a escribir no lo reabre solo (`ChatSheetScreenTest.kt:111-127`, mutaciones `a10`, `a11`, `a12`). Que el diálogo se retire sin cerrar automáticamente el chat es el comportamiento seguro: la persona ve el mensaje ya enviado y decide si salir (ahora directo) o seguir escribiendo.
  - Mismo patrón para el pie de foto en `sendPicture` (`ChatSheet.kt:200-205`).

### R357 — Temporizador del modo cocina (`CookingScreen.kt:137-146,250`)
- `StepTimer.instruction` pasa a `var` y un `SideEffect` lo actualiza tras cada composición confirmada (`if (step != null) timer?.instruction = step.instruction`), sin romper la continuidad cuando solo se corrige el texto (`BackAndRotationTest.kt:331-344`).
- Resuelve ambos escenarios de Codex y coincide con lo que espera quien cocina:
  - Si primero se corrige el texto, la persona pulsa «Empezar» y luego otra persona ajusta los minutos, `old.instruction` coincide con el texto que la persona inició y el temporizador sigue contando con los minutos nuevos (`BackAndRotationTest.kt:391-399`).
  - Si otro paso («Hornear», 5 min) ocupó el sitio, la persona lo inició y después vuelve el paso anterior («Batir los huevos», 8 min), `old.instruction` es «Hornear» y el temporizador nuevo espera parado a que alguien pulse «Empezar» (`BackAndRotationTest.kt:402-411`).
  - Cubierto por las mutaciones `c1`–`c5`.

### R359 — Cabecera y lista en pantallas bajas (`SharedComposables.kt:132-150`, `FamilyChangeScreenTest.kt:525-590`)
- `HeaderAndList` no ha necesitado cambios funcionales en esta ronda; la cobertura nueva valida las cuatro expectativas de uso real con `LazyListState` y contador de actualizaciones (`FamilyChangeScreenTest.kt:552-590`, mutación `f6`):
  - En el primer arrastre ascendente la cabecera se mueve y la lista permanece exactamente en `(0, 0)`.
  - Con un lanzamiento rápido (`60 ms`), la inercia pasa de apartar la cabecera a desplazar la lista (`firstVisibleItemIndex > 5`).
  - Al cambiar de altura (`200 dp → 600 dp → 200 dp`) se conserva la posición exacta de lectura de la lista (además del foco y texto en `ShoppingAddBar`, `FamilyChangeScreenTest.kt:611-628`).
  - Al bajar desde el inicio de la lista, primero reaparece completa la cabecera con `refreshed == 0` y solo un arrastre posterior dispara «Actualizar» (`refreshed == 1`).
- Compra entra también en la prueba de ida y vuelta desde una fila (`FamilyChangeScreenTest.kt:546-547`).

---

## 3. Dictamen del rango completo (`6a3c020..5a4ec67`) y contraste documental

### Rango completo (diseño, riesgo y aislamiento familiar)
- **Aislamiento entre familias:** sin regresiones ni vías nuevas de fuga. `chatOpen`, `conversationsOpen` e `initialConversation` siguen ligados a `activeFamilyId` (`RecetasApp.kt:409-413`), por lo que cambiar de familia desmonta de inmediato el chat, su borrador y el diálogo de `LeaveFormOnBack`. Los formularios de notas, despensa y recetas conservan `formOwner()` sin alterar el destino de guardado; `DiscardedChangesDialog` mantiene el filtrado por `activeFamilyId` y el lote congelado (`DiscardedChangesDialog.kt:30-35`). `RequestSessionTest.kt:436` distingue ya a Bea y Ana (`R350`).
- **Navegación «Atrás»:** coherente en todo el flujo. Orden de `BackHandler` correcto entre pestañas y búsqueda global (`RecetasApp.kt:498-499`), chats y bandeja (`ChatSheet.kt:188`, `ConversationsScreen.kt:75`), detalle y formulario de notas y despensa (`NotesScreens.kt:98,287`, `StockScreens.kt:108,316`), y bloqueo durante el guardado de recetas (`RecipeFormScreen.kt:104,337`).
- **Giro, modo noche y densidad (`AndroidManifest.xml:22`, `Pizarra.kt:132-145`, `RecipeDetailScreen.kt:144-167,209`):** los 9 `configChanges` evitan recrear la actividad en los giros y cambios cubiertos sin mantener estado obsoleto en `MainActivity.kt`; `BoardSystemBar` y `BehindSystemBars` reaccionan a `darkTheme` separando `setDecorFitsSystemWindows`, y `pastPhoto` se recalcula con `density` (`SystemBarsTest.kt:65-91`, `BackAndRotationTest.kt:365-379,438-451`).
- **Legibilidad con letra grande y móvil girado:** `DiscardedChangesDialog.kt:50-71` (`LazyColumn` con título desplazable, `heading()` y recuento a partir de 2 avisos), `MainSections.kt:67-77` (`FamilyChats` dentro de `NotesScreen` y oculto al leer/escribir notas) y `HeaderAndList` en Familia, Despensa y Compra.

### Contraste de `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md` con el código
- **`docs/roadmap.md` (`23-24,29`):** coincide exactamente con el alcance implementado en 3.1 y con los aplazables registrados en 3.2 (`H288`, `R329`, `R336`, `R337`, `R349`) y 6.2 (`R347`, `H283`).
- **`HANDOFF.md` (`9-26`):** coincide con el código, los recuentos (`672` pruebas, `49/49` mutaciones, escaneo salida `0`), las rutas y los residuos declarados. Dos matices menores:
  - En `HANDOFF.md:17`, al enumerar los límites de la heurística del temporizador, falta mencionar el caso de sustitución por otro paso con exactamente los mismos minutos (detallado en **H290**).
  - En `HANDOFF.md:25`, la lista «Sin probar» en emulador cita expresamente R348 y las barras, aunque tampoco se han vuelto a mirar en emulador el resto de arreglos de las rondas 2 y 3 (confirmación del chat, temporizador y título desplazable de avisos); `CONTINUAR.md:7607` sí lo aclara bien al indicar «Mirado en el emulador (Android 13) antes de los arreglos de la revisión».
- **`CONTINUAR.md` (`7596-7607`):** refleja con exactitud los cambios de usuario, el nivel H, la ausencia de despliegue/versión y lo no probado, salvo la pequeña imprecisión de `CONTINUAR.md:7603` recogida en **H290**.

---

## 4. Hallazgos

### H290 — Baja (introducido por este cambio; aplazable, no impide aprobar)
- **Ubicación:** `CONTINUAR.md:7603`, `HANDOFF.md:17` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/CookingScreen.kt:138-146`
- **Descripción:** `CONTINUAR.md:7603` afirma sin matices «Si en su sitio queda otro paso, su temporizador espera a que alguien lo empiece», y `HANDOFF.md:17` lista los límites de la heurística («Si cambian a la vez el texto y los minutos, se para; dos pasos con el mismo texto no se distinguen») omitiendo el caso de igual duración.
- **Escenario concreto:** Una persona tiene en marcha el paso 1 («Batir los huevos», 5 min). Otra persona edita la receta, elimina ese paso y en la posición 1 queda el paso siguiente («Dejar reposar», también de 5 min). Como `remember(index, step?.timerMinutes)` conserva deliberadamente el temporizador cuando solo cambia el texto (para no reiniciar la cuenta atrás ante una corrección ortográfica, ya que el servidor regenera los identificadores de paso al guardar), el temporizador sigue corriendo con el tiempo restante anterior y `SideEffect` adopta el texto «Dejar reposar» en lugar de esperar parado.
- **Propuesta mínima:** No cambiar el código (es un compromiso inevitable mientras los pasos no conserven identificador estable en el servidor; cambiar la clave de `remember` rompería la continuidad ante correcciones de texto). En la siguiente actualización documental o en 3.2, matizar `CONTINUAR.md:7603` («si en su sitio queda otro paso con otra duración, su temporizador espera a que alguien lo empiece») y añadir en `HANDOFF.md:17` que otro paso con exactamente los mismos minutos no se distingue de una corrección del texto.

---

## 5. Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w31b/.superpowers/revision-65r3/`, sin ejecutar comandos, modificar archivos ni lanzar subagentes):**
  - `diff-correccion.patch` (321 líneas), `diff-tarea.patch` (1.798 líneas), `ronda2-codex.md`, `ronda2-antigravity.md`, `log.txt`.
  - `evidencia.json`: commit coincidente (`5a4ec670ab3b3332937fdc7a2b95aedf9445ee42`), `base_commit` coincidente (`6a3c0209536882b190400d87ed5e456be93f9a80`), 22 `owned_paths` en correspondencia exacta 1 a 1 con `diff-tarea.patch`, perfil `android` con `exit_code: 0`.
  - `tests.txt`: recuento verificado clase a clase — 52 clases, 672 pruebas de Android (`+5` frente a la ronda 2: `+2` en `BackAndRotationTest`, `+2` en `ChatSheetScreenTest`, `+1` en `FamilyChangeScreenTest`), 0 omitidas, 0 fallos o errores.
  - `mutaciones/resultados.txt`: verificados 49 identificadores distintos (`49/49` detectadas, incluidas las 5 nuevas `c5`, `a10`, `a11`, `a12` y `f6`).
  - `scan.txt`: Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 URI ficticias no verificadas (`example.test`) ajenas a esta tarea; sin bloqueantes.
  - Lectura de archivos completos en `fuentes/`: `ChatSheet.kt`, `CookingScreen.kt`, `SharedComposables.kt`, `ConversationsScreen.kt`, `DiscardedChangesDialog.kt`, `MainSections.kt`, `NotesScreens.kt`, `StockScreens.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `RecetasApp.kt`, `Pizarra.kt`, `AndroidManifest.xml`, `MainActivity.kt`, `RecetasViewModel.kt` (tramo de envío de chat familiar y privado), `BackAndRotationTest.kt`, `ChatSheetScreenTest.kt`, `FamilyChangeScreenTest.kt`, `SystemBarsTest.kt`, `DiscardedChangesDialogTest.kt`, `SpokenOnceTest.kt`, `RequestSessionTest.kt` (tramo relevante), `HANDOFF.md`, `CONTINUAR.md` (tramo reciente) y `roadmap.md`.
  - *Nota:* Las 672 pruebas, las 49 mutaciones y el escaneo de seguridad son evidencia aportada por el implementador, no ejecuciones independientes de esta sesión.
- **No ejecutado / pendiente:**
  - Pruebas Gradle, mutaciones, escaneo, verificación criptográfica del SHA-256 de `evidencia.json` y `validate-review-ledger.mjs` (restricción de solo lectura sin comandos en esta sesión).
  - Las capturas de `capturas/` no se volvieron a abrir en esta ronda porque corresponden a la ronda 2 y esas pantallas no han cambiado desde entonces (ya inspeccionadas en la ronda 2).
  - Por parte del implementador: sin probar en teléfono real, sin TalkBack, sin compilación release y sin volver a comprobar en el emulador (Android 13 ni Android 15+) los cambios de las rondas 2 y 3 (reserva recomendada antes de publicar la próxima versión de Android).
- **Revisiones pendientes:** ronda 3 de Codex sobre `5a4ec670ab3b3332937fdc7a2b95aedf9445ee42`.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
