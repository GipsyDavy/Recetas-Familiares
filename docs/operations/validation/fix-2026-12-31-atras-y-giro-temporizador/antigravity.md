Commit: c3d5168764eaceff834c092c9ffab29696de4505
Evidencia-SHA256: 9c8bf4bda652e0d5e9d0465fe0a5c12be4f45c1d3f48e89961acd8e9bb7e84e6
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

## 1. Resumen y criterio de cierre (ronda 3 de 3)

- **Qué impide aprobar:** **Nada.** Queda cerrado **H293** (`Baja`), y las correcciones a los hallazgos de Codex de la ronda 2 (**R366**, **R367** y **R368**) resuelven con una regla más sencilla y conservadora los escenarios en los que la cuenta podía pasar a otro paso o reiniciarse al pulsar tarde. Con la ronda 3 favorable de Codex y el gate en verde, el rango completo (`6a3c020..c3d5168`) puede integrarse en `main` (solo cambia Android, sin migración, sin despliegue de servidor ni publicación de versión).
- **Qué puede ir a una tarea posterior (reservas no bloqueantes):**
  - **H294 (`Media`, introducido en `c3d5168`):** desajuste entre `times()` (que convierte `null` a `0`) y `twins()` (que compara `Int?` sin normalizar) junto con indexación directa sin guarda en `CookingScreen.kt:279,285-286`. Si `timerMinutes = 0` puede llegar a Room, alternar `0` y `null` en un paso de texto repetido con todos los identificadores nuevos lanzaría `IndexOutOfBoundsException`. Como en esta sesión de solo lectura no se ha podido verificar en `Repositories.kt` ni en el backend si `0` se rechaza o se normaliza a `null` antes de llegar a Room, queda como reserva aplazable (con la recomendación de verificarlo y aplicar el arreglo de una línea en el 3.2 o antes de publicar si `0` es persistible).
  - **Reserva operativa previa a publicar Android:** comprobar en emulador y teléfono real (con TalkBack y en compilación release) todo lo cambiado desde la primera revisión —seguimiento del temporizador en cocina, pregunta de salida del chat, aviso de cambios descartados, cabeceras que se apartan (incluida la brusquedad del tirón corto anotada en `HANDOFF.md:38`) y barras del sistema al alternar claro/oscuro—. Como fusionar en `main` no saca versión, no impide aprobar.
  - **Anteriores a esta tarea (ya declarados o repartidos en `docs/roadmap.md`):** pérdida de formularios al cambiar de pestaña o abrir la búsqueda (`H288`, en 3.2), edición de mensajes enviados (`R336`, en 3.2), pérdida si Android cierra el proceso en segundo plano, recreación al cambiar idioma o tamaño de letra, e identificadores estables de pasos al guardar en el escritorio (requiere tocar servidor/escritorio, fuera de esta tarea).

---

## 2. Hallazgos

### H294 — Media — `CookingSteps.placeOf` puede lanzar `IndexOutOfBoundsException` si un paso repetido alterna `timerMinutes` entre `0` y `null`

**Introducido en `c3d5168` (`diff-correccion.patch`). Aplazable (reserva; comprobar alcance en `Repositories.kt`/backend antes de publicar).**

- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/CookingScreen.kt:279,285-286`
- **Escenario concreto:** En la ronda 2 (`fbc87cd`), `placeOf` protegía el acceso a `after.twins()` comprobando `before.twins().takeIf { it.size == twins.size }`. En `c3d5168`, esa guarda se sustituyó por `if (timesNow != times) return null`, seguido de acceso directo `after.twins()[before.twins().indexOf(index)]`. Sin embargo:
  - `times(text)` (línea `279`) normaliza `it.timerMinutes ?: 0`, por lo que colapsa `null` y `0` en el mismo valor `0`.
  - `twins()` (línea `285`) compara `this[it].timerMinutes == step.timerMinutes` como `Int?`, donde `null != 0`.
  - Si una receta tiene dos pasos con igual texto, por ejemplo `[("Reposar", 0), ("Reposar", 5)]`, la persona está en el paso `0` (`timerMinutes = 0`, sin temporizador activo según `timerOf`) y recibe una actualización con todos los identificadores nuevos `[("Reposar", null), ("Reposar", 5)]` (o al revés, `null → 0`), entonces `times == [0, 5]` y `timesNow == [0, 5]` coinciden, `before.twins()` devuelve `[0]`, `after.twins()` devuelve `[]`, y `after.twins()[0]` lanza `IndexOutOfBoundsException` en `LaunchedEffect(cooking)`, cerrando la aplicación.
  - *Límite de verificación (honestidad):* `RecipeFormScreen.kt:314,326` no bloquea `"0"` en el formulario (`toIntOrNull()`) y `CookingScreen.kt:295` trata defensivamente `timerMinutes <= 0` (`takeIf { it > 0 }`). En esta sesión acotada a `revision-66r3/` no se han podido leer `Repositories.kt`, `RecipeInput.kt`, `RecipeFormDialog.java` ni la validación del servidor, por lo que no queda verificado si `timerMinutes = 0` puede guardarse realmente en Room o si se rechaza/normaliza antes. (`mutaciones/huecos.mjs` solo prueba duraciones `[5, 8]`, nunca `null` ni `0`.)
- **Propuesta mínima:** Eliminar el colapso `null`/`0` en `CookingScreen.kt:279` ordenando los `Int?` tal cual:
  ```kotlin
  fun List<RecipeStepEntity>.times(text: String) =
      filter { it.instruction == text }.map { it.timerMinutes }.sortedWith(nullsFirst())
  ```
  (o normalizar con el mismo criterio `timerMinutes?.takeIf { it > 0 } ?: 0` tanto en `times()` como en `twins()`), garantizando matemáticamente que `timesNow == times` implica `before.twins().size == after.twins().size`. Añadir una prueba unitaria en `CookingStepsTest.kt` con `0` y `null` en un paso repetido. Si el implementador confirma que `Repositories.kt` y el servidor rechazan o normalizan `0`, puede ir sin riesgo al sprint 3.2; si `0` puede persistirse en Room, conviene corregirlo antes de publicar Android.

---

## 3. Dictamen sobre H293 y las correcciones de la ronda 2

| Hallazgo | Dictamen | Verificación en `c3d5168` |
|---|---|---|
| **H293** (`Baja`, Antigravity) | **Cerrado** | Eliminado el comentario obsoleto de `BackAndRotationTest.kt:555` que contradecía el KDoc de `step(...)`; queda únicamente el KDoc exacto sobre el guardado en escritorio (`BackAndRotationTest.kt:555-556`). |
| **R366** (`Alta`, Codex) | **Resuelto** | En `CookingScreen.kt:279-286`, con identificadores renovados y texto repetido, solo se sigue si el multiconjunto de duraciones de todas las apariciones de ese texto (`timesNow == times`) no ha cambiado. Si cambian dos duraciones (`Reposar 5 / Reposar 30` → `Reposar 8 / Reposar 5`), devuelve `null` y espera parado en `8:00`, tanto en marcha como en pausa y ante una segunda sincronización (`CookingStepsTest.kt:193-205`, mutación `c7`). |
| **R367** (`Alta`, Codex) | **Resuelto** | En `CookingScreen.kt:289-293`, si el texto desaparece, solo se acepta un paso nuevo único entre los mismos vecinos inmediatos (`place - 1` y `place + 1`, contando principio y fin) y sin que haya variado cuántas veces aparece cada vecino. Una lista parcial `[Lavar 5]` tras `[Pelar, Batir 5]` (con o sin lista vacía en medio) ya no hereda la cuenta de `Batir`, mientras que la receta de un solo paso corregido y la lista completa sí siguen bien (`CookingStepsTest.kt:208-239`, mutaciones `c13`, `c17`). Actualizados también `CookingScreen.kt:240` y `HANDOFF.md:17-20`. |
| **R368** (`Media`, Codex) | **Resuelto** | `CookingSteps.go(to)` (`CookingScreen.kt:251-256`) valida `to == index || to !in 0..list.size || list.isEmpty()` sobre el estado vigente y devuelve `Boolean`. En `CookingScreen.kt:145-150,175,187,200`, botones, gestos y teclas de volumen pasan por `stepBy` usando `cooking.index` actual, y el sonido y la vibración solo salen cuando `go` devuelve `true`. Cubierto en `CookingStepsTest.kt:242-254` y mutaciones `c18`, `c19`. |

---

## 4. Dictamen de UX y riesgo: la regla nueva desde quien cocina

La regla de `CookingSteps.placeOf` (`CookingScreen.kt:274-293`) es **más corta, más predecible y más fácil de entender desde la cocina** que la de la ronda 2:

- **Cuándo sigue la cuenta atrás:**
  1. **Ediciones en Android que conservan algún identificador:** manda el identificador del paso en curso. Si lo mueven, añaden o quitan otros pasos, o corrigen su texto, la cuenta sigue con los segundos que quedaban (incluido el `+1 min`); si solo cambian sus minutos, cuenta los nuevos sin pararse.
  2. **Ediciones con todos los identificadores nuevos (escritorio o sustitución de todas las filas en Android):**
     - **Texto único (regla a):** si el texto aparece una vez antes y una después, sigue ese paso aunque lo muevan o cambien sus minutos.
     - **Texto repetido sin cambiar tiempos (regla b):** si hay varios pasos con el mismo texto y el conjunto de sus tiempos no ha cambiado, sigue al que coincide (y entre idénticos, al del mismo orden).
     - **Texto corregido (regla c):** si el texto desaparece y hay un único paso nuevo exactamente entre los mismos vecinos pegados (sin que estos se hayan repetido más o menos que antes), sigue con la cuenta si los minutos no cambiaron.
- **Cuándo la ve parada (fallo cerrado en la cocina):**
  - Si borran su paso, si cambian a la vez texto y minutos, si hay ambigüedad por varios pasos nuevos o vecinos cambiados, si en una descarga partida falta un vecino reconocible, o si en el escritorio añaden, quitan o cambian minutos de un paso con el mismo texto que el que se cocina.
  - Detener el reloj cuando en el escritorio se toca el tiempo de un paso con texto repetido es un criterio prudente y comprensible: en la cocina, ver el temporizador en «Empezar» ante un cambio ambiguo es preferible a que el reloj siga corriendo sobre un paso distinto al empezado.
- **Pulsaciones, gestos y teclas de volumen:** al centralizar el avance en `stepBy` y `CookingSteps.go`, un toque tardío cuando la sincronización acaba de mover el paso ya no lo reinicia ni emite sonido/vibración en vacío.
- **Límites residuales asumibles:** con todos los identificadores renovados, un paso distinto insertado entre exactamente los mismos vecinos con los mismos minutos (incluido el caso muy acotado de un corte de paginación >200 filas que omita justo el paso en curso) o el intercambio de dos pasos idénticos son indistinguibles mirando solo la lista; resolverlo requiere identificadores estables desde el escritorio/servidor, fuera del alcance de esta tarea.
- **Aislamiento familiar:** intacto. `CookingScreen` se recuerda por `recipe.id` y se desmonta al cambiar de familia o cerrar sesión (`selectedRecipe` va ligado a `activeFamilyId` y `MainShell` depende de la sesión); `stepsFor(recipe.id)` filtra por `familyIdFlow` en `RecetasViewModel.kt:844-848`.

---

## 5. Dictamen del rango completo (`6a3c020..c3d5168`) y contraste documental

### Rango completo (sprint 3.1)
- **Volver atrás (`RecetasApp.kt:498-499`, `ChatSheet.kt:188-192,233`, `ConversationsScreen.kt:75`, `NotesScreens.kt:98`, `StockScreens.kt:108`, `RecipeFormScreen.kt:96-104,337`):** jerarquía LIFO coherente (`BackHandler` de detalle/formulario/chat sobre búsqueda, búsqueda sobre pestaña distinta de Recetas), limpieza de `searchQuery` al cerrar búsqueda, retorno desde detalle de nota y despensa, y bloqueo de «Atrás» y «Cancelar» mientras se guarda una receta.
- **Preguntas antes de perder lo escrito (`SharedComposables.kt:154-180`):** `LeaveFormOnBack` cubre todos los campos editables en notas, despensa, recetas (incluidos ingredientes y pasos con su orden) y ambos chats (también desde la flecha superior). Si el mensaje en vuelo se envía con el diálogo abierto y no queda otro borrador, el diálogo desaparece y `asking` se restablece para no reabrirse al volver a escribir (`ChatSheetScreenTest.kt:114-144`).
- **Girar, modo noche y densidad (`AndroidManifest.xml:22`, `MainActivity.kt`, `Pizarra.kt:129-145`, `RecipeDetailScreen.kt:142-167,209`):** los 9 `configChanges` evitan recrear `MainActivity` sin dejar estado obsoleto en la actividad, conservan paso, temporizador, formularios y «Más tarde» de cambios descartados (`R193`), reaplican las barras del sistema al cambiar entre claro y oscuro (`SystemBarsTest.kt:62-92`) y recalculan `pastPhoto` si cambia la densidad (`BackAndRotationTest.kt:412-426`).
- **Listas con el móvil girado y letra grande (`SharedComposables.kt:133-150`, `MainSections.kt:67-77`, `NotesScreens.kt:102-198`, `StockScreens.kt:138-203`, `RecetasApp.kt:886-903`, `DiscardedChangesDialog.kt:50-71`):** `HeaderAndList` mantiene la misma estructura de nodos al variar el alto (sin perder foco, borrador ni posición), aparta la cabecera antes de mover la lista y la devuelve antes de disparar `PullToRefreshBox`; al leer o escribir una nota los chats no quitan espacio; y `DiscardedChangesDialog` desplaza el título con `heading()`, muestra el recuento si hay más de un aviso (`H180`) y virtualiza con `LazyColumn` con clave `occurrence` (`R201`, probado con 1.000 avisos).
- **Seguridad y aislamiento familiar:** sin cambios de servidor, contratos, migraciones, autenticación ni permisos. `chatOpen`, `conversationsOpen` e `initialConversation` siguen ligados a `activeFamilyId` (`RecetasApp.kt:409-413`), `DiscardedChanges` conserva el filtrado por `activeFamilyId` y el lote congelado (`DiscardedChangesDialog.kt:30-45`), y `RequestSessionTest.kt:436` distingue ya el segundo acceso anulado (`bea`) del tercero (`ana`, `R350`).

### Contraste documental con el código
- **`HANDOFF.md:1-46`:** coincide con `c3d5168`. Describe con exactitud el nuevo comportamiento de `CookingSteps` (incluido el caso de sustituir todas las filas en Android y el límite de lista partida), las correcciones de las rondas 1 y 2, las cifras de validación (`698` pruebas, `64/64` mutaciones, escaneo salida `0`), los residuos y lo no probado en emulador ni en teléfono real.
- **`CONTINUAR.md:7596-7607`:** coincide con el código y el nivel H, no promete despliegue ni versión, y distingue lo mirado en el emulador (Android 13) antes de los arreglos de lo comprobado solo con pruebas y capturas. Su resumen del temporizador (`CONTINUAR.md:7603`) es fiel a alto nivel sin hacer promesas absolutas que contradigan los límites detallados en `HANDOFF.md:17-20`.
- **`docs/roadmap.md:23-29`:** coincide con lo cerrado en el 3.1 (`R348` incluido) y con los residuos repartidos al 3.2 (`R329`, `R336`, `R337`, `H288`, `R349`) y al 6.2 (`R347`, `H283`).

---

## 6. Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w31b/.superpowers/revision-66r3/`, sin ejecutar comandos, modificar archivos ni lanzar subagentes):**
  - `encargo-antigravity.md`, `diff-correccion.patch` (178 líneas, 3 archivos), `diff-tarea.patch` (2.325 líneas, 23 archivos), `ronda2-codex.md`, `ronda2-antigravity.md`, `log.txt`, `mutaciones/huecos.mjs`, `mutaciones/errores.mjs`.
  - `evidencia.json`: `commit` `c3d5168764eaceff834c092c9ffab29696de4505`, `base_commit` `6a3c0209536882b190400d87ed5e456be93f9a80`, `supersedes: ["fix-2026-12-23-atras-y-giro"]`, correspondencia exacta entre los 23 `owned_paths` y `diff-tarea.patch` (y los 3 archivos de `diff-correccion.patch` dentro de ellos), perfil `android` con `exit_code: 0`.
  - `tests.txt`: recuento sumado manualmente clase a clase — 53 clases, **698 pruebas** de Android (`+4` respecto a `fbc87cd`, todas en `CookingStepsTest`, que pasa de 19 a 23), 0 omitidas, 0 fallos o errores.
  - `mutaciones/resultados.txt`: verificados 64 identificadores distintos (`a1`–`a12`, `b1`–`b8`, `c1`–`c19`, `d1`–`d9`, `e1`–`e4`, `f1`–`f7`, `g1`–`g3`, `k2`, `k9`), **64/64** detectados (`+3` nuevos en `c17`, `c18`, `c19`).
  - `scan.txt`: ejecutado el `2026-12-31 08:26:03` (tras el commit `c3d51687` de las `08:25:55`); Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 URI ficticias no verificadas (`example.test`) ajenas a esta tarea; resultado OK sin bloqueantes.
  - Lectura de archivos completos en `fuentes/`: `CookingScreen.kt`, `CookingStepsTest.kt`, `BackAndRotationTest.kt`, `ChatSheet.kt`, `ChatSheetScreenTest.kt`, `ConversationsScreen.kt`, `DiscardedChangesDialog.kt`, `DiscardedChangesDialogTest.kt`, `MainSections.kt`, `NotesScreens.kt`, `StockScreens.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `SharedComposables.kt`, `Pizarra.kt`, `AndroidManifest.xml`, `MainActivity.kt`, `SystemBarsTest.kt`, `SpokenOnceTest.kt`, `HANDOFF.md`, `roadmap.md`, más los tramos relevantes de `RecetasApp.kt`, `FamilyChangeScreenTest.kt`, `RequestSessionTest.kt`, `RecetasViewModel.kt` y `CONTINUAR.md`.
  - *Nota:* Las 698 pruebas, las 64 mutaciones, el escaneo de seguridad y el barrido de `huecos.mjs` son evidencia aportada por el implementador, no ejecuciones independientes de esta sesión.
- **No ejecutado / pendiente:**
  - Ejecución de Gradle, mutaciones, `huecos.mjs`, Semgrep/TruffleHog, cálculo criptográfico del SHA-256 de `evidencia.json` y `validate-review-ledger.mjs` (sesión de solo lectura sin comandos).
  - Inspección de `Repositories.kt`, `RecipeInput.kt`, `RecipeFormDialog.java` o validación de `timerMinutes = 0` en el servidor (fuera de `revision-66r3/`).
  - `owasp-compliance-checker`, no ejecutado en esta sesión; no se emite certificación OWASP.
  - Capturas de `capturas/` no reabiertas porque pertenecen a pantallas sin cambios desde la tarea anterior.
  - Por parte del implementador: sin probar en teléfono real, sin TalkBack, sin compilación release y sin comprobar en emulador los arreglos posteriores a la primera revisión (incluida la brusquedad del tirón con la cabecera a la vista).
- **Revisiones pendientes:** ronda 3 de Codex sobre `c3d5168764eaceff834c092c9ffab29696de4505` (y `validate-review-ledger.mjs --gate` antes de integrar en `main`).

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
