Commit: fbc87cd737ecc1b19e20dc36abc64aec91fd3f4b
Evidencia-SHA256: 7ffe2e62dd2d1da8ed5f96c55ad1e359138ce9a37e345fc152b48cb3b33ab5f4
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

## 1. Resumen y criterio de cierre (ronda 2 de 3)

- **Qué impide aprobar:** **Nada.** Quedan cerrados **H291** (`Alta`) y **H292** (`Baja`), y las correcciones a los hallazgos de Codex de la ronda 1 (**R362**, **R364** y **R365**) resuelven los riesgos detectados sin introducir regresiones visibles ni ampliar la superficie de riesgo familiar. Con una revisión favorable de Codex en ronda 2 y el gate en verde, esta tarea puede integrarse en `main` (no despliega servidor ni publica versión).
- **Qué puede ir a una tarea posterior (reservas no bloqueantes):**
  - **H293 (`Baja`, introducido en este cambio):** comentario interno obsoleto en la fábrica de pasos de `BackAndRotationTest.kt:555` que contradice el KDoc corregido en la línea siguiente. Aplazable a cualquier edición futura de ese archivo.
  - **Reserva operativa previa a publicar Android:** comprobar en emulador y en teléfono real (con TalkBack y en compilación release) todo lo cambiado desde la primera revisión —seguimiento de paso y temporizador en cocina, pregunta de salida del chat, aviso de cambios descartados, cabeceras que se apartan (incluida la brusquedad del tirón corto anotada en `HANDOFF.md:32`) y barras de sistema al alternar claro/oscuro—. Como fusionar en `main` no saca versión ni despliega nada, no impide aprobar.
  - **Anteriores a esta tarea (ya declarados o repartidos en `docs/roadmap.md`):** pérdida de formularios al cambiar de pestaña o abrir la búsqueda (`H288`, en 3.2), edición de mensaje enviado (`R336`, en 3.2), pérdida al cerrar Android el proceso en segundo plano y recreación al cambiar idioma o tamaño de letra.

---

## 2. Hallazgos

### H293 — Baja — Comentario interno obsoleto en la fábrica de pasos de `BackAndRotationTest.kt`

**Introducido en `fbc87cd` (`diff-correccion.patch`). Aplazable (no impide aprobar).**

- **Ubicación:** `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/BackAndRotationTest.kt:555-557`
- **Escenario concreto:** Al corregir R362 se añadió el KDoc exacto en la línea `556` (`/** Con un identificador nuevo cada vez, como al guardar la receta en el escritorio. */`), pero quedó encima la línea `555` (`// El servidor cambia el identificador de los pasos cada vez que se guarda la receta`), que repite la premisa demasiado amplia corregida en `CookingScreen.kt:242` y `CookingStepsTest.kt:18-22`. Puede confundir a quien mantenga la suite más adelante, sin afectar al comportamiento ni a las pruebas.
- **Propuesta mínima:** Eliminar la línea `555` de `BackAndRotationTest.kt` cuando se vuelva a tocar el archivo.

---

## 3. Dictamen sobre H291, H292 y las correcciones de la ronda 1

| Hallazgo | Dictamen | Verificación en `fbc87cd` |
|---|---|---|
| **H291** (`Alta`, igual que R363) | **Cerrado** | `CookingScreen.kt:152,189,202` sustituye `goTo` con índice capturado por `val stepBy by rememberUpdatedState { delta: Int -> go(cooking.index + delta) }`, usado tanto en `pointerInput(Unit)` como en `onKeyEvent`. Probado en `BackAndRotationTest.kt:371-391` (`1 → 2 → 3 → 2 → 1`, gesto tras reordenar y paso final tras botón «Siguiente») y validado por la mutación `c15`. |
| **H292** (`Baja`) | **Cerrado** | `CONTINUAR.md:7607` detalla ahora todo lo cambiado tras la primera revisión que solo se verificó con pruebas y capturas (cocina al editar la receta, pregunta del chat, aviso de cambios, cabeceras y barras), en línea con `HANDOFF.md:33`. Además, `CONTINUAR.md:7603` sustituye la afirmación absoluta sobre pasos que no arrancan solos por «Si no se puede saber cuál era, el temporizador espera parado». |
| **R362** (`Alta`, diseño y riesgo) | **Resuelto** | `CookingSteps.placeOf` (`CookingScreen.kt:273-288`) prioriza el identificador cuando la lista nueva comparte alguno con la anterior (edición en Android); si no queda ninguno (guardado `PUT` desde escritorio), usa pareja `(instruction, timerMinutes)` con orden si el número de idénticos no varía, luego texto único antes y después si cambiaron los minutos, y por último vecinos con `indexOfFirst`/`indexOfLast` para evitar que un vecino repetido estreche falsamente el hueco. Cubierto por 7 pruebas nuevas en `CookingStepsTest.kt:147-241` y mutaciones `c3, c5, c6, c7, c11, c13`. |
| **R364** (`Media`, diseño y riesgo) | **Resuelto** | `CookingSteps.update` (`CookingScreen.kt:258`) ignora `steps.isEmpty()` antes de reemplazar `list` y `CookingScreen.kt:135` lee directamente `cooking.timer` (el invariante `step == null ⇒ timer == null` se mantiene en todas las ramas). `LaunchedEffect(timer, timer?.running)` no se cancela durante el hueco. Cubierto por `BackAndRotationTest.kt:352-368` (70 s con lista vacía) y mutación `c16`. |
| **R365** (`Baja`, diseño y riesgo) | **Resuelto** | `val finished = before.isNotEmpty() && current == null` (`CookingScreen.kt:263-264`) conserva `index = steps.size` si la receta terminada mengua y vuelve a crecer (`CookingStepsTest.kt:280-294`, mutación `c8`), sin confundirlo con una receta que empezó sin pasos (`before.isNotEmpty()`). Y si quitan el último paso mientras se cocina (`current != null`, `place == null`), `index.coerceAtMost(steps.lastIndex)` deja visible el paso anterior, parado (`CookingStepsTest.kt:233-241`, mutación `c14`), en vez de saltar a «¡Buen provecho!». |

---

## 4. Dictamen de UX y riesgo del modo cocina ante ediciones simultáneas

Lo que ve quien cocina cuando otra persona cambia la receta **se entiende bien y falla cerrado en los casos ambiguos**:

- **Seguir en su paso:** Si el paso se mueve, se inserta otro delante, se corrige su redacción o se ajustan sus minutos, la pantalla sigue en ese paso con su cuenta (conservando el tiempo restante y el `+1 min` si los minutos no cambian, o contando los nuevos minutos en marcha si solo cambian los minutos). Con pasos de texto repetido y distintos minutos, ya no se roba la marcha entre ellos ni en ediciones de Android ni en guardados del escritorio.
- **Verlo parado si se lo quitan o cambia todo:** Si eliminan el paso en curso, queda visible el que ocupe su lugar (o el anterior si era el último) con el reloj entero y parado («Empezar»). Si cambian texto y minutos a la vez —también con el mismo identificador en Android, donde no puede borrarse la única fila de pasos— el temporizador espera parado (`CookingScreen.kt:266`), decisión conservadora y fácil de entender.
- **Seguir viendo los pasos si la lista queda vacía:** En una emisión vacía transitoria al sincronizar no parpadea la pantalla ni se detiene la cuenta. Si otra persona borra de verdad todos los pasos mientras alguien cocina, conservar en pantalla los pasos que ya estaba siguiendo (con su temporizador) hasta salir del modo cocina es más útil y menos brusco en una cocina que dejarle la pantalla en blanco a medias.
- **Aislamiento familiar:** Al cambiar de familia o cerrar sesión, `CookingScreen` se desmonta (`selectedRecipe` va ligado a `activeFamilyId` y `MainShell` depende de `isLoggedIn`), por lo que la retención ante listas vacías no puede filtrar pasos entre familias ni cuentas.
- **Límites residuales proporcionados y asumibles:** En guardados con todos los identificadores renovados (escritorio por `PUT`, y también en el caso remoto de sustituir en Android todos los pasos existentes de la receta sin conservar ningún identificador), un paso nuevo en el mismo hueco con idénticos minutos es indistinguible de una corrección de texto y entre pasos idénticos se sigue el mismo orden si el recuento coincide; si una sustitución completa llega partida en dos páginas de sincronización, la cuenta puede pausarse pero no saltar a otro paso.

---

## 5. Dictamen del rango completo (`6a3c020..fbc87cd`) y contraste documental

### Rango completo
- **Volver atrás (`RecetasApp.kt:498-499`, `ChatSheet.kt:188-192,233`, `ConversationsScreen.kt:75`, `NotesScreens.kt:98`, `StockScreens.kt:108`, `RecipeFormScreen.kt:96-104,337`):** Jerarquía correcta de `BackHandler` (detalle/formulario/chat sobre búsqueda, búsqueda sobre pestaña distinta de Recetas), cierre de búsqueda limpiando consulta, retorno desde detalle de nota y despensa, y bloqueo de «Atrás» y «Cancelar» mientras se guarda una receta.
- **Preguntas antes de perder lo escrito (`SharedComposables.kt:154-180`):** `LeaveFormOnBack` cubre todos los campos editables en notas, despensa, recetas (incluidos ingredientes y pasos) y ambos chats (también desde la flecha del `TopAppBar`). Si un mensaje enviado se confirma con el diálogo abierto y no queda otro texto, el diálogo se cierra y `asking` se baja para no reabrirse al escribir de nuevo (`ChatSheetScreenTest.kt:114-144`).
- **Girar, modo noche y densidad (`AndroidManifest.xml:22`, `MainActivity.kt`, `Pizarra.kt:129-145`, `RecipeDetailScreen.kt:142-167,209`):** Los 9 `configChanges` evitan recrear la actividad sin dejar estado obsoleto en `MainActivity`, conservan paso, temporizador, formularios y el «Más tarde» de cambios descartados (`R193`), actualizan las barras del sistema al cambiar entre claro y oscuro (`SystemBarsTest.kt:62-92`) y recalculan `pastPhoto` si cambia la densidad (`BackAndRotationTest.kt:412-426`).
- **Listas con el móvil girado y letra grande (`SharedComposables.kt:133-150`, `MainSections.kt:67-77`, `NotesScreens.kt:102-135`, `StockScreens.kt:138-145`, `RecetasApp.kt:886-903`, `DiscardedChangesDialog.kt:50-71`):** `HeaderAndList` conserva los mismos nodos al variar la altura (sin perder texto ni posición al girar o abrir teclado), aparta primero la cabecera y la devuelve antes de disparar `PullToRefreshBox`, oculta los chats al leer o editar una nota, y el diálogo de cambios descartados desplaza su título con `heading()`, indica el recuento con más de un aviso (`H180`) y usa `LazyColumn` con clave `occurrence` (`R201`, probado con 1.000 avisos).
- **Aislamiento familiar y seguridad:** Sin nuevas superficies de fuga entre familias ni cambios de servidor, contratos, migraciones o permisos. `chatOpen`, `conversationsOpen` e `initialConversation` siguen ligados a `activeFamilyId` (`RecetasApp.kt:409-413`); `DiscardedChanges` mantiene el filtro por `activeFamilyId` y el lote congelado (`DiscardedChangesDialog.kt:30-45`); `RequestSessionTest.kt:436` distingue ya el segundo acceso cancelado (`bea`) del tercero (`ana`, `R350`).

### Contraste de `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md` con el código
- **`HANDOFF.md:1-42`:** Coincide con el código de `fbc87cd`, las correcciones de ronda 1, las cifras de validación (`694` pruebas, `61/61` mutaciones, escaneo salida `0`), los residuos y lo pendiente de probar en emulador/teléfono.
- **`CONTINUAR.md:7596-7607`:** Refleja fielmente el comportamiento real del código, el nivel H, la ausencia de versión/despliegue y lo que se verificó solo con pruebas y capturas.
- **`docs/roadmap.md:23-24,29`:** Coincide con lo incluido en 3.1 (`R348`) y con los pendientes repartidos a 3.2 (`R329`, `R336`, `R337`, `H288`, `R349`) y 6.2 (`R347`, `H283`).

---

## 6. Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w31b/.superpowers/revision-66r2/`, sin ejecutar comandos, modificar archivos ni lanzar subagentes):**
  - `encargo-antigravity.md`, `diff-correccion.patch` (343 líneas, 4 archivos), `diff-tarea.patch` (2.237 líneas, 23 archivos), `ronda1-codex.md`, `ronda1-antigravity.md`, `log.txt`.
  - `evidencia.json`: commit `fbc87cd737ecc1b19e20dc36abc64aec91fd3f4b`, `base_commit` `6a3c0209536882b190400d87ed5e456be93f9a80`, `supersedes: ["fix-2026-12-23-atras-y-giro"]`, correspondencia exacta entre los 23 `owned_paths` y `diff-tarea.patch` (y los 4 archivos de `diff-correccion.patch` dentro de ellos), perfil `android` con `exit_code: 0`.
  - `tests.txt`: recuento sumado manualmente clase a clase — 53 clases, **694 pruebas** de Android (`+9` respecto a `ab38c04`: `+2` en `BackAndRotationTest` hasta 31, `+7` en `CookingStepsTest` hasta 19), 0 omitidas, 0 fallos o errores.
  - `mutaciones/resultados.txt`: verificados 61 identificadores distintos (`a1`–`a12`, `b1`–`b8`, `c1`–`c16`, `d1`–`d9`, `e1`–`e4`, `f1`–`f7`, `g1`–`g3`, `k2`, `k9`), **61/61** detectados.
  - `scan.txt`: Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 URI ficticias no verificadas (`example.test`) ajenas a esta tarea; resultado OK sin bloqueantes.
  - Lectura de archivos completos en `fuentes/`: `CookingScreen.kt`, `CookingStepsTest.kt`, `BackAndRotationTest.kt`, `ChatSheet.kt`, `ChatSheetScreenTest.kt`, `ConversationsScreen.kt`, `DiscardedChangesDialog.kt`, `DiscardedChangesDialogTest.kt`, `MainSections.kt`, `NotesScreens.kt`, `StockScreens.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `RecetasApp.kt`, `SharedComposables.kt`, `Pizarra.kt`, `AndroidManifest.xml`, `MainActivity.kt`, `SystemBarsTest.kt`, `SpokenOnceTest.kt`, `HANDOFF.md`, `roadmap.md`, más los tramos relevantes de `FamilyChangeScreenTest.kt`, `RequestSessionTest.kt`, `RecetasViewModel.kt` y `CONTINUAR.md`.
  - *Nota:* Las 694 pruebas, las 61 mutaciones y el escaneo de seguridad son evidencia aportada por el implementador, no ejecuciones independientes de esta sesión.
- **No ejecutado / pendiente:**
  - Ejecución de Gradle, mutaciones, Semgrep/TruffleHog, comprobación criptográfica del SHA-256 de `evidencia.json` y `validate-review-ledger.mjs` (sesión de solo lectura sin comandos).
  - `owasp-compliance-checker`, no ejecutado en esta sesión; no se emite certificación OWASP.
  - Capturas de `capturas/` no reabiertas porque pertenecen a pantallas sin cambios desde la tarea anterior.
  - Por parte del implementador: sin probar en teléfono real, sin TalkBack, sin compilación release y sin comprobar en emulador los arreglos posteriores a la primera revisión (incluida la brusquedad del tirón con la cabecera a la vista).
- **Revisiones pendientes:** ronda 2 de Codex sobre `fbc87cd737ecc1b19e20dc36abc64aec91fd3f4b` (y gate antes de integrar en `main`).

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
