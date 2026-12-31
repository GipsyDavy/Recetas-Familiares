Commit: 6970fdbb9c2de55882bd725f812427ffc68da06d
Evidencia-SHA256: 90a855c2c418f7f656efa272401cdf1f97f5389ea69dc53efd9314d421fc3ecf
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

## Resumen y criterio de cierre

- **Sin bloqueantes:** no hay hallazgos `Bloqueante`, `Alta` ni `Media`. Todos los hallazgos de la ronda 1 de este ámbito (**H284** a **H288**) y las correcciones a los de Codex (**R351** a **R356**) quedan cerrados de forma coherente y proporcionada.
- **Aplazable (no impide aprobar ni fusionar):** **H289** (`Baja`, introducido por este cambio), detalle menor de redacción en el diálogo de salida del chat; y la comprobación práctica en emulador o teléfono real de los arreglos de esta ronda (`HeaderAndList` con gesto real, barras del sistema al cambiar claro/oscuro y aviso con letra grande) antes de publicar la próxima versión de Android (fusionar esta tarea no despliega ni saca versión).

---

## Cierre de hallazgos de la ronda 1 (H284–H288) y valoración funcional

- **H284 (`Alta`) — Cerrado.** `FamilyScreen` se ha retirado (`MainSections.kt:67-77`, `RecetasApp.kt:703-709`). `NotesScreen` recibe `FamilyChats` y los coloca junto a «Buscar notas» en la cabecera de `HeaderAndList`, manteniendo `PullToRefreshBox` por fuera igual que en Despensa y Compra (`NotesScreens.kt:100-199`). Al leer o escribir una nota (`writingOrReading`), los chats desaparecen (evitando también descartar la nota al tocar un chat) y `+ Nota` permanece siempre a la vista. Confirmado en `FamilyChangeScreenTest.kt:516-540,579-587` y visualmente en `capturas/hoja-Grande.png`, `capturas/hoja-Normal.png` y `capturas/hoja-Vertical.png`.
- **H285 (`Alta`) — Cerrado.** `HeaderAndList` (`SharedComposables.kt:132-149`) añade un `NestedScrollConnection` (`headerFirst`) cuyo `onPreScroll` desplaza primero la cabecera con `scroll.dispatchRawDelta(-available.y)` cuando el gesto sube (`available.y < 0`), sin interferir con el arrastre descendente (`onPostScroll` recupera primero la cabecera en `Column(verticalScroll)` antes de llegar a `PullToRefreshBox`) ni con el deslizado horizontal para borrar. Verificado con listas de 12 elementos arrastrando desde una fila y volviendo a los chats/buscador en `FamilyChangeScreenTest.kt:516-540` (Familia y Despensa; Compra comparte exactamente la misma estructura `PullToRefreshBox` → `HeaderAndList` y queda cubierta al llegar a `Pan 0` en `FamilyChangeScreenTest.kt:499-513` y en las tres hojas de `capturas/`).
- **H286 (`Media`) — Cerrado.** `DiscardedChangesDialog.kt:50-71` mete el título «Cambios que no se han guardado» dentro del `LazyColumn` conservando `headlineSmall`, color `onSurface` y semántica `heading()`, liberando altura en apaisado con letra al doble. Verificado en `DiscardedChangesDialogTest.kt:118-127` (`w568dp-h320dp`, `fontScale = 2f`) y mutación `e4`. No hay captura visual de este diálogo en `capturas/`.
- **H287 (`Baja`) — Cerrado.** «Cancelar» se deshabilita mientras `saving == true` (`RecipeFormScreen.kt:337`, probado en `BackAndRotationTest.kt:294` y mutación `a9`); el cuerpo del aviso pasa a «Se perderán los cambios.» (`SharedComposables.kt:161`); y el posible desfase inicial en edición de recetas no aplica porque `RecipeDetailScreen.kt:175,342` entrega `ingredients` y `steps` ya cargados al invocar `onEdit`.
- **H288 (`Baja`) — Cerrado.** `docs/roadmap.md:24` recoge en el 3.2 la pérdida de formularios al cambiar de pestaña o abrir la búsqueda (H288); `CONTINUAR.md:7598-7607` corrige la fecha a `2026-12-31` y refleja con fidelidad el comportamiento y lo no probado; `HANDOFF.md:13-25` coincide con el código y declara las pruebas pendientes y que cambiar tamaño de letra o idioma sigue recreando la actividad.
- **Coherencia con el resto de correcciones de la ronda 2 (R351–R356):**
  - **Temporizador (`CookingScreen.kt:136-143`):** dado que el servidor regenera identificadores al guardar la receta, comprobar `old.instruction == instruction` al reconstruir `StepTimer` por cambio de minutos evita que otro paso o un temporizador quitado y vuelto a poner arranque solo, conservando el paso en marcha si solo cambian los minutos o si una sincronización corrige solo el texto. El límite conocido (editar texto y minutos a la vez deja el temporizador parado con los nuevos minutos) falla del lado seguro y está documentado.
  - **Chats (`ChatSheet.kt:187-188,229`):** tanto «Atrás» como la flecha superior pasan por `LeaveFormOnBack(typed = { draft.trim() }, leave = "Salir sin enviar", onLeave = onClose)`. Ignora espacios en blanco, sale directo tras enviar y no afecta al aislamiento al cambiar de familia (`chatOpen` y `conversationsOpen` siguen ligados a `activeFamilyId` en `RecetasApp.kt:444-446`).
  - **Barras del sistema y densidad (`Pizarra.kt:129-145`, `RecipeDetailScreen.kt:142-167,209`):** `BoardSystemBar` y `BehindSystemBars` reaplican sus ajustes al cambiar entre claro y oscuro (`darkTheme`), manteniendo `setDecorFitsSystemWindows` en un efecto aparte para no reinyectar márgenes; `pastPhoto` se recuerda con `density`. Verificado en `SystemBarsTest.kt:65-91` y `BackAndRotationTest.kt:365-379`.
  - **Pruebas de `HeaderAndList` (`FamilyChangeScreenTest.kt:560-576`, `BackAndRotationTest.kt:407`):** nombre ajustado y verificación de `ShoppingAddBar` al cruzar 360 dp en ambos sentidos (texto, foco, visibilidad y no recreación de la lista).
  - **Inspección de `capturas/` (`hoja-Grande.png`, `hoja-Normal.png`, `hoja-Vertical.png`):** en `hoja-Vertical.png` las tres secciones y «Nueva nota» mantienen cabecera fija y márgenes limpios; en `hoja-Normal.png` y `hoja-Grande.png`, tras desplazar la cabecera se ven completos los primeros elementos (`Truco 0`, `Harina 0`, `Pan 0`), «Nueva nota» arranca sin chats encima y `+ Nota` / `+ Producto` permanecen accesibles. (En `568×320` al doble de letra, antes de desplazar, `+ Producto` cubre parcialmente la etiqueta «Queda poco» en Despensa, pero al estar ahora en la cabecera desplazable queda libre en cuanto se sube unos dp.)

---

## Hallazgos

### H289 — Baja (introducido por este cambio; aplazable a 3.2 o posterior)
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/SharedComposables.kt:153-169` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ChatSheet.kt:187`
- **Problema:** Al reutilizar `LeaveFormOnBack` en `ChatSheet` solo se personaliza `leave = "Salir sin enviar"`, de modo que el diálogo de confirmación en los chats mezcla redacción de mensajería con redacción de formularios («Se perderán los cambios.» y botón «Seguir editando»).
- **Escenario concreto:** Una persona escribe un mensaje nuevo en el chat familiar o privado y pulsa «Atrás» o la flecha superior. Aparece el diálogo con título «¿Salir sin enviar?», cuerpo «Se perderán los cambios.» y botones «Seguir editando» / «Salir sin enviar». Se entiende y protege bien el borrador, pero «cambios» y «editando» suenan menos naturales cuando se redacta un mensaje nuevo.
- **Propuesta mínima:** En una tarea posterior (p. ej. 3.2), aceptar parámetros opcionales con valor por defecto en `LeaveFormOnBack` para el cuerpo (`detail: String = "Se perderán los cambios."`) y el botón de permanecer (`stay: String = "Seguir editando"`), pasando en `ChatSheet` «Se perderá el mensaje que estás escribiendo.» y «Seguir escribiendo».

---

## Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w31b/.superpowers/revision-65r2/`, sin ejecutar comandos, modificar archivos ni lanzar subagentes):**
  - `diff-correccion.patch`, `diff-tarea.patch`, `log.txt`, `ronda1-antigravity.md`, `ronda1-codex.md`, `evidencia.json` (`commit` coincidente, 21 `owned_paths` coincidentes con el diff, `exit_code: 0`), `tests.txt` (recuento verificado: 52 clases, 667 pruebas de Android, 0 omitidas, 0 fallos o errores), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI ficticias no verificadas en archivos ajenos al cambio), `mutaciones/resultados.txt` (44/44 detectadas).
  - Capturas inspeccionadas: `capturas/hoja-Grande.png`, `capturas/hoja-Normal.png` y `capturas/hoja-Vertical.png`.
  - Archivos completos en `fuentes/`: `AndroidManifest.xml`, `MainActivity.kt`, `ChatSheet.kt`, `ConversationsScreen.kt`, `CookingScreen.kt`, `DiscardedChangesDialog.kt`, `MainSections.kt`, `NotesScreens.kt`, `RecetasApp.kt`, `RecipeDetailScreen.kt`, `RecipeFormScreen.kt`, `SharedComposables.kt`, `StockScreens.kt`, `Pizarra.kt`, `BackAndRotationTest.kt`, `DiscardedChangesDialogTest.kt`, `FamilyChangeScreenTest.kt`, `SpokenOnceTest.kt`, `SystemBarsTest.kt`, `RequestSessionTest.kt` (tramo relevante), `HANDOFF.md`, `CONTINUAR.md` (tramo reciente) y `roadmap.md`.
- **No revisado / no ejecutado:**
  - No se ejecutaron pruebas, compilaciones, mutaciones ni `--authorship` desde esta sesión (restricción de solo lectura sin comandos).
  - `RecipeBookScreen.kt` y `Theme.kt` no figuran en `fuentes/` (el paso síncrono de ingredientes/pasos se contrastó en `RecipeDetailScreen.kt:175,342` y la prioridad de efectos de `RecetasTheme` sobre las barras quedó respaldada por `SystemBarsTest.kt:65-91` y las mutaciones `g1`/`g2`).
  - `DiscardedChangesDialog` no cuenta con imagen en `capturas/`; su legibilidad en `568×320` al doble de letra se respalda en el código y en `DiscardedChangesDialogTest.kt:118-127` con `@GraphicsMode(NATIVE)`.
  - Por parte del implementador (declarado en `HANDOFF.md` y `CONTINUAR.md`): sin probar en teléfono real, sin TalkBack, sin compilación release y sin repetir en emulador los arreglos de la ronda 2 (`HeaderAndList`, barras al cambiar de modo, confirmación en chats, temporizador y título desplazable de avisos). **Reserva recomendada antes de publicar la próxima versión de Android:** comprobar en emulador o teléfono real (incluido Android 15+) el gesto de `HeaderAndList` (ida, vuelta y actualizar) y las barras del sistema al cambiar claro/oscuro en marcha.
- **Revisiones pendientes:** ronda 2 de Codex sobre `6970fdbb9c2de55882bd725f812427ffc68da06d`.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
