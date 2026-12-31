Commit: 61ddde1c24ebf2bf0722a6a405188ccce84dbe16
Evidencia-SHA256: dc8ed6a54016c22a5b31ab951e87691cfaa188c42c48b9b2046c74f83d80227e
Veredicto: APROBADA

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

## 1. Resumen y criterio de cierre (ronda 1 de 3)

- **Qué impide aprobar:** **Nada.** Queda cerrado **H294** (el mismo fallo que **R369** de Codex) y también la reserva de pruebas **R370**. El rango completo (`6a3c0209..61ddde1c`, sprint 3.1) es coherente en diseño, UX, aislamiento familiar y documentación. Solo cambia Android, sin migración, sin cambios de servidor ni de contrato: fusionarlo en `main` no despliega nada ni saca versión.
- **Qué puede ir a una tarea posterior o antes de publicar Android (no impide aprobar la integración en `main`):**
  - **Comprobación previa a publicar Android (ya declarada en `HANDOFF.md` y `CONTINUAR.md`):** revisar en emulador y teléfono real (con TalkBack y en compilación release) todo lo cambiado tras la primera revisión —`CookingSteps` ante ediciones sincronizadas, pregunta de salida del chat, aviso de cambios descartados, `HeaderAndList` (incluido si resulta brusco el tirón corto que lleva la lista unas tres veces más lejos con la cabecera visible) y barras del sistema al cambiar entre claro y oscuro—.
  - **Anteriores a este rango (ya repartidos o declarados):** pérdida de formularios a medias al cambiar de pestaña o abrir la búsqueda (`H288`, en 3.2), edición de mensajes enviados (`R336`, en 3.2), pérdida si Android cierra el proceso en segundo plano, recreación de pantalla al cambiar idioma o tamaño de letra en ajustes del sistema, y conservar identificadores estables de pasos al guardar recetas desde el escritorio (fuera de alcance; requiere tocar escritorio/servidor).

---

## 2. Hallazgos

**Sin hallazgos nuevos** (siguiente identificador disponible: `H295`). No se ha detectado ningún defecto de diseño, riesgo o discordancia documental ni en la corrección `c3d5168..61ddde1` ni en el rango completo `6a3c020..61ddde1`.

---

## 3. Dictamen sobre H294 (R369), R370 y lo introducido en `61ddde1` (`diff-correccion.patch`)

Este commit toca únicamente dos archivos dentro de `owned_paths`: `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/CookingScreen.kt` y `android/app/src/test/java/org/gipsybuho/recetasfamiliares/ui/CookingStepsTest.kt`.

| Hallazgo / cambio | Estado | Verificación en `61ddde1` |
|---|---|---|
| **H294 / R369** (`Media`/`Alta`, introducido en `c3d5168`) | **Cerrado** | `CookingScreen.kt:267,279,285,297-299` unifica el criterio en `minutesOf(step) = step.timerMinutes?.takeIf { it > 0 } ?: 0`, usado por `times()`, `twins()`, la comprobación de conservación del temporizador en `update()` y `timerOf()`. |
| **R370** (`Baja`, pruebas en `c3d5168`) | **Cerrado** | `CookingStepsTest.kt:202-204,212-222` utiliza `receiveSame()` para conservar los identificadores ya descargados en las segundas emisiones de R366 y R367, y ejecuta R367 tanto con la cuenta en marcha como en pausa (y con o sin emisión vacía intermedia). |
| **Prueba exhaustiva nueva** | **Correcta** | `CookingStepsTest.kt:252-277` (`conCualquierCambioLaCuentaSoloSigueEnElMismoPaso`) recorre `1.174.656` transiciones sobre la clase real `CookingSteps` con duraciones `null`, `0`, `5` y `8`. |

### Garantía estructural del cierre de H294

- En `CookingScreen.kt:279-286`, `times(text)` proyecta cada paso con `it.instruction == text` mediante `::minutesOf` y ordena la lista resultante; `twins()` selecciona los índices con `this[it].instruction == step.instruction && minutesOf(this[it]) == minutesOf(step)`.
- Como ambas operaciones aplican exactamente la misma función total y determinista `minutesOf` (`null`, `0` y negativos colapsan a `0`; positivos se conservan) sobre listas inmutables y en el hilo principal, `timesNow == times` garantiza matemáticamente igual multiplicidad para cada valor de `minutesOf`, por lo que `after.twins().size == before.twins().size`.
- Además, `placeOf` solo se invoca cuando `current = before.getOrNull(index)` es no nulo, así que `index` pertenece siempre a `before.twins()` y `before.twins().indexOf(index)` queda estrictamente en `0 until after.twins().size`. El acceso `after.twins()[...]` no puede lanzar `IndexOutOfBoundsException` para ningún `Int?`.
- En `CookingScreen.kt:267`, la guarda `place != null && now != null && current != null && minutesOf(now) == minutesOf(current)` trata de forma coherente `null` y `0` (sin temporizador en ambos casos) tanto con identificadores renovados como conservados. No usar `getOrNull()` es una decisión defendible porque, al estar garantizada la invariante, evitaría enmascarar una futura regresión.
- Cobertura aportada sobre este arreglo: `sinMinutosYConCeroEsLoMismo` (`CookingStepsTest.kt:235-249`, ambos sentidos `null ↔ 0` en el paso activo y en el paso vecino con cuenta en marcha), la prueba exhaustiva de `1.174.656` cambios (`CookingStepsTest.kt:252-277`) y las dos mutaciones nuevas `c20` y `c21` (`mutaciones/errores.mjs:39-40`, ambas detectadas en `mutaciones/resultados.txt:39-40`).
- *Nota sobre la prueba exhaustiva:* aunque reutiliza la misma instancia `cooking` entre iteraciones, cada iteración aplica `update(rows(before))` con identificadores frescos, ajusta `go(place)` si `cooking.index != place` y fija `timer?.running = true`, dejando todo el estado relevante (`list`, `index`, existencia de `timer` y `running`, ya que `update` no lee `left` ni `total`) determinado por `(before, place)`. Su espacio exacto cubre recetas de 1 a 3 pasos sobre alfabetos de dos textos (`{A, B}` hacia `{A, N}` y `{A, B}`), con duraciones `{null, 0, 5, 8}` (sin `8` en el tercer paso) e identificadores renovados: `1.288 × 912 = 1.174.656` casos verificados.

---

## 4. Dictamen del rango completo (`6a3c0209..61ddde1c`, sprint 3.1)

Lo evaluado aquí corresponde al trabajo heredado (`6a3c0209..c3d51687`) junto con la corrección de `61ddde1c`:

1. **Volver atrás (`RecetasApp.kt:498-499`, `ChatSheet.kt:188-192,233`, `ConversationsScreen.kt:75`, `NotesScreens.kt:98`, `StockScreens.kt:108`, `RecipeFormScreen.kt:96-104,337`, `CookingScreen.kt:152`):**
   - Precedencia LIFO coherente en Compose: chats y detalles/formularios sobre la búsqueda, búsqueda sobre pestaña distinta de Recetas (limpiando `searchQuery`), y cierre de la app solo desde la raíz de Recetas.
   - En `RecipeForm`, mientras `saving == true`, un `BackHandler {}` posterior a `LeaveFormOnBack` bloquea la salida y «Cancelar» queda deshabilitado; si el guardado falla, `saving` vuelve a `false` y la pregunta antes de perder cambios vuelve a proteger lo escrito.
2. **Preguntas antes de perder lo escrito (`SharedComposables.kt:154-180`, `NotesScreens.kt:287`, `StockScreens.kt:316`, `RecipeFormScreen.kt:96-102`, `ChatSheet.kt:188-192,233`):**
   - `LeaveFormOnBack` compara el estado actual de todos los campos editables (incluidos ingredientes, pasos y su orden en recetas; «Notas» avanzadas en despensa; `draft.trim()` en ambos chats, también desde la flecha superior).
   - Si un mensaje de chat en vuelo se confirma mientras el diálogo está abierto y no queda otro borrador, `nothingToLose` oculta el diálogo y `LaunchedEffect` reinicia `asking = false` para que no reaparezca al volver a escribir (`ChatSheetScreenTest.kt:114-144`).
3. **Girar, modo noche y densidad (`AndroidManifest.xml:22`, `MainActivity.kt`, `Pizarra.kt:129-145`, `RecipeDetailScreen.kt:142-167,209`):**
   - Los 9 flags de `android:configChanges` en `MainActivity` evitan la recreación innecesaria; `MainActivity` no guarda estado dependiente de configuración en campos locales, así que paso, temporizador, formularios y avisos pospuestos con «Más tarde» (`R193`) sobreviven al giro.
   - `BoardSystemBar` y `BehindSystemBars` vinculan su efecto a `darkTheme`, manteniendo el color e iconos de barras al cambiar claro/oscuro (`SystemBarsTest.kt:65-92`), y `RecipeDetail` recalcula `pastPhoto` si cambia `LocalDensity` (`BackAndRotationTest.kt:412-426`).
4. **Listas con el móvil girado y letra grande (`SharedComposables.kt:133-150`, `MainSections.kt:67-77`, `NotesScreens.kt:102-198`, `StockScreens.kt:138-203`, `RecetasApp.kt:886-903`, `DiscardedChangesDialog.kt:50-71`):**
   - `HeaderAndList` conserva los mismos nodos al cruzar `360.dp` de altura (sin perder foco, texto escrito ni posición de la lista), aparta primero la cabecera al desplazar hacia arriba y la devuelve antes de activar `PullToRefreshBox` (`FamilyChangeScreenTest.kt:506-630`). Al abrir o editar una nota, los chats no ocupan pantalla (`NotesScreens.kt:102,132`).
   - `DiscardedChangesDialog` desplaza el título con `heading()`, indica el recuento cuando hay más de un aviso (`H180`) y virtualiza con `LazyColumn` y clave `occurrence` (`R201`, probado con 1.000 avisos).
5. **Qué ve quien cocina si otra persona cambia la receta (`CookingScreen.kt:129-203,238-300`):**
   - **Edición que conserva algún identificador (Android):** sigue estrictamente el identificador del paso en curso (incluso si se mueve o se corrige su texto); si cambian sus minutos y no su texto, cuenta los nuevos sin pararse; si borran ese identificador, el nuevo paso que ocupe su sitio espera parado.
   - **Edición con todos los identificadores nuevos (escritorio o sustitución completa en Android):** sigue si el texto es único antes y después; con texto repetido, solo si el multiconjunto de duraciones normalizadas (`minutesOf`) de ese texto no ha cambiado (conservando el orden relativo entre idénticos); si el texto desapareció, solo si hay un único paso nuevo exactamente entre los mismos vecinos inmediatos sin variar la multiplicidad de esos vecinos. Ante cualquier ambigüedad o cambio simultáneo de texto y minutos, el reloj espera parado.
   - Botones, gestos y teclas de volumen leen el paso vigente mediante `stepBy` y `CookingSteps.go`, evitando reinicios o sonido/vibración en vacío ante pulsaciones tardías.
   - **Límites residuales aceptables y declarados:** con todos los identificadores renovados, una sustitución entre exactamente los mismos vecinos con iguales minutos (incluido un corte de descarga parcial que omita el paso en curso) o el intercambio de dos pasos idénticos son indistinguibles mirando solo la lista; resolverlo requiere identificadores estables desde el escritorio/servidor, fuera de este sprint.
6. **Aislamiento familiar y seguridad (revisión estática OWASP sobre el alcance modificado):**
   - Sin cambios de backend, contratos, migraciones, permisos, almacenamiento de credenciales ni canales en tiempo real. `AndroidManifest.xml` mantiene `allowBackup="false"`, `networkSecurityConfig` y los permisos previos sin ampliación.
   - `MainShell` liga `chatOpen`, `conversationsOpen` e `initialConversation` a `activeFamilyId` y filtra listas con `collectOf(activeFamilyId, ...)`; `CookingScreen` recuerda `CookingSteps` por `recipe.id` y `stepsFor(recipe.id)` filtra por `familyIdFlow` (`RecetasViewModel.kt:844-848`); `DiscardedChanges` mantiene el filtrado por `activeFamilyId` y el lote congelado (`DiscardedChangesDialog.kt:30-45`); `RecipeForm` fija `owner = remember { viewModel.formOwner() }`.
   - `RequestSessionTest.kt:436` mejora la distinción entre el segundo acceso anulado (`bea`) y el tercero (`ana`, `R350`).
   - `owasp-compliance-checker` no está disponible en esta sesión: no se emite certificación OWASP.

---

## 5. Contraste documental (`HANDOFF.md`, `CONTINUAR.md`, `docs/roadmap.md`)

- **`HANDOFF.md:1-41`:** coincide con `61ddde1`. Refleja la tarea activa `fix-2026-12-31-cocina-sigue-el-paso`, la cadena de sustituciones, las reglas y límites reales de `CookingSteps`, las correcciones de `R369`/`H294` y `R370`, las cifras exactas de validación (`700` pruebas, `66/66` mutaciones, escaneo salida `0`), los residuos, el aviso de inercia de cabecera para emulador y lo no probado en teléfono real, TalkBack ni compilación release.
- **`CONTINUAR.md:7596-7607`:** coincide con el código y el nivel H, no promete despliegue ni publicación, y distingue lo observado en el emulador (Android 13) antes de los arreglos de lo comprobado después solo con pruebas y capturas.
- **`docs/roadmap.md:23-29`:** coincide con el alcance cerrado en el 3.1 (incluido `R348`) y con los residuos aplazados al 3.2 (`R329`, `R336`, `R337`, `H288`, `R349`) y al 6.2 (`R347`, `H283`).

---

## 6. Validación ejecutada y no ejecutada

- **Verificado por este agente (solo lectura dentro de `C:/tmp/w31b/.superpowers/revision-67/`, sin ejecutar comandos, modificar archivos ni lanzar subagentes):**
  - Lectura de `encargo-antigravity.md`, `diff-correccion.patch` (146 líneas, 2 archivos), `diff-tarea.patch` (2.377 líneas, 23 archivos), `ronda3-codex.md`, `ronda3-antigravity.md`, `log.txt`, `mutaciones/errores.mjs` y `mutaciones/resultados.txt`.
  - Contraste de `evidencia.json`: `commit` `61ddde1c24ebf2bf0722a6a405188ccce84dbe16`, `base_commit` `6a3c0209536882b190400d87ed5e456be93f9a80`, `supersedes: ["fix-2026-12-23-atras-y-giro", "fix-2026-12-31-atras-y-giro-temporizador"]`, correspondencia exacta de los 23 `owned_paths` con `diff-tarea.patch` (y los 2 de `diff-correccion.patch` contenidos en ellos), perfil `android` con `exit_code: 0` ejecutado el `2026-12-31T08:18:31.486Z` (`09:18:31 +0100`, posterior al commit `61ddde1c` de las `09:06:47 +0100`).
  - Recuento manual de `tests.txt`: 53 clases, **700 pruebas** de Android (`+2` respecto a `c3d5168`, ambas en `CookingStepsTest`, que pasa de 23 a 25), 0 omitidas, 0 fallos o errores.
  - Recuento manual de `mutaciones/resultados.txt`: **66/66** mutaciones distintas detectadas (`a1`–`a12`, `b1`–`b8`, `c1`–`c21`, `d1`–`d9`, `e1`–`e4`, `f1`–`f7`, `g1`–`g3`, `k2`, `k9`; `+2` nuevas en `c20` y `c21`).
  - Revisión de `scan.txt` (`2026-12-31 09:06:51`, posterior a `61ddde1c`): Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI ficticias no verificadas (`example.test`) en archivos ajenos a esta tarea; salida OK sin bloqueantes.
  - Lectura de archivos en `fuentes/`: `CookingScreen.kt`, `CookingStepsTest.kt`, `ChatSheet.kt`, `ChatSheetScreenTest.kt`, `ConversationsScreen.kt`, `DiscardedChangesDialog.kt`, `DiscardedChangesDialogTest.kt`, `MainSections.kt`, `NotesScreens.kt`, `StockScreens.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `SharedComposables.kt`, `Pizarra.kt`, `AndroidManifest.xml`, `MainActivity.kt`, `SystemBarsTest.kt`, `SpokenOnceTest.kt`, `HANDOFF.md`, `roadmap.md`, más los tramos relevantes de `RecetasApp.kt`, `RecetasViewModel.kt`, `RequestSessionTest.kt` y `CONTINUAR.md` (y `BackAndRotationTest.kt` / `FamilyChangeScreenTest.kt` en el diff).
  - *Nota de honestidad:* las 700 pruebas, las 66 mutaciones y el escaneo son evidencia aportada por el implementador, no ejecuciones independientes de esta sesión.
- **No ejecutado / pendiente:**
  - Ejecución de Gradle, pruebas unitarias, mutaciones, Semgrep/TruffleHog, cálculo criptográfico del SHA-256 de `evidencia.json` y `validate-review-ledger.mjs` (sesión estrictamente de solo lectura sin comandos).
  - `owasp-compliance-checker` (no disponible/no ejecutado).
  - Inspección de `capturas/` (sin cambios desde la primera tarea).
  - Por parte del implementador: sin probar en teléfono real, sin TalkBack, sin compilación release y sin comprobar en emulador los arreglos posteriores a la primera revisión (incluida la brusquedad del tirón corto en `HeaderAndList`).
- **Revisiones pendientes:** ronda 1 de Codex sobre `61ddde1c24ebf2bf0722a6a405188ccce84dbe16` y `validate-review-ledger.mjs --gate` antes de integrar en `main`.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
