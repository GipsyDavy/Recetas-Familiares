Commit: e7d2e401bfa7b35bdd6d369d94e03dce6314b8ca
Evidencia-SHA256: 448692cdbe5773fcb8174b04db0155e24a96d1c079f111159cc6ddd5dc1ab3e7
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

---

## Resumen de dictamen

**Ronda 3 de 3 (última ronda).** Las correcciones aplicadas sobre `5f246b2` cierran H271 y H272 de la ronda 2, resuelven los cuatro hallazgos bloqueantes de Codex (R319 a R322) y R323, y quedan cubiertas por pruebas nuevas (589 en total) y 62 de 62 mutaciones detectadas. La inspección visual directa de las diez capturas de `capturas/` confirma fidelidad a `DESIGN.md` y legibilidad con letra grande. No queda ningún hallazgo bloqueante ni alto que impida aprobar la integración en `main` (sin desplegar ni publicar versión).

### Qué impide aprobar vs. qué puede ir a una tarea posterior

- **Impide aprobar:** Nada (`0` Bloqueantes, `0` Altas).
- **Puede ir a una tarea posterior (reservas de esta ronda):**
  - **H274 (Media, introducido por este cambio):** en `ShoppingListRepository.addToListOrNew` (`Repositories.kt:1663-1671`), cuando `listId == null`, tras pasar `allowed()` se delega en `createList` y `addItem`, que releen `sessionStore.formOwner()` / `sessionStore.familyId` en lugar de fijar la familia de la receta. Es una carrera sin punto de suspensión entre hilos (ventana de nanosegundos, solo sin lista abierta y con cambio de familia concurrente en segundo plano); aplazable al sprint 6.2 junto a R25/R26.
  - **H275 (Baja, introducido por este cambio):** en `MenuScreen.kt:214`, las filas desplegadas de desayuno y merienda conservan `end = 54.dp` aunque no tienen flecha a la derecha, desperdiciando ancho con letra grande (`capturas/menu-1.5x.png`).
  - **H276 (Baja, introducido por este cambio):** en `TimerRing` (`CookingScreen.kt:217-220, 375-393`), en horizontal con letra `2x` en pantallas compactas, el botón «+ 1 min» sin `autoSize` puede estrechar el espacio de «Empezar» / «Otra vez» por debajo de su tamaño mínimo escalado (`8.sp` a `2x`); aplazable al sprint 3.1.
  - **Aplazados anteriores, correctamente trazados:** punto 3 de H270 (filtro «Con lo que hay en casa» sin normalizar tildes ni excluir caducados/cantidad cero, anterior a esta tarea), R311 y R312 en el escritorio (sprint 5), consultas sin numerar de miembros/presencia/estadísticas/ranking y residuos declarados (3.1, 3.2, 5, 6.1 y 6.2).
  - **Comprobaciones obligatorias antes de publicar versión:** teléfono físico, navegación y locución reales con TalkBack, `Hyphens.Auto` con diccionarios de español del dispositivo, y comportamiento de `BehindSystemBars` y teclado en Android 15 o posterior.

---

## Estado de H271 a H273 y evaluación de diseño/riesgo de R319 a R323

| ID | Estado | Verificación en `e7d2e40` |
|---|---|---|
| **H271** | **Cerrado** | `CookingScreen.kt:340-372` sustituye la división por `fontScale` por `height.dp.toSp()` e interlineado proporcional en `.em` (`(lineHeight.value / height).em`), evitando el encogimiento por escala no lineal desde Android 14 y manteniendo fijo el alto total dentro del aro (`64 dp + 20 dp = 84 dp`, muy por debajo del diámetro interior incluso en el aro de `148 dp` en horizontal). Además, el botón de acción del reloj (`384-391`) incorpora `Modifier.weight(1f, fill = false)` y `TextAutoSize.StepBased` para no partir «Empezar». Confirmado en `SpokenOnceTest.conLetraGrandeElRelojSigueCentradoEnElAro`, `conLetraGrandeElBotonDelRelojNoParteLaPalabra`, mutaciones `f11`, `f12`, `f16` y las nuevas capturas `capturas/reloj.png` y `capturas/reloj-2x.png` (ver detalle menor en horizontal en H276). |
| **H272** | **Cerrado** | `RecipeDetailScreen.kt:234` cambia la fila de valoración media a `clearAndSetSemantics`, y `488` elimina `pantry?.note` de `stateDescription` porque el texto visible de la misma casilla ya incluye `· falta` / `· queda poco` / `· caducado`. Verificado en `RecipeDetailScreenTest.laValoracionMediaSeDiceUnaVez`, `elBotonNoEstaDentroDeLaCasilla` y mutaciones `f13`, `f14`. |
| **H273** | **Cerrado por declaración del encargo (no contrastado en archivo)** | El encargo indica que `targetSdk` es `36` en `android/app/build.gradle.kts`, en cuyo caso Android 15+ impone borde a borde siempre y la guarda `SDK_INT < VANILLA_ICE_CREAM` de `RecipeDetailScreen.kt:154` es correcta. No he podido leer `android/app/build.gradle.kts` por estar fuera de `C:/tmp/w7/.superpowers/revision-63r3/`, y sigue pendiente probar en un Android 15+ real antes de sacar versión. |
| **R319** | **Cerrado** | `RecetasViewModel.kt:248-249, 960-962` dirige los avisos de «+ Lista» a un `MutableSharedFlow` propio (`familyMessage`, sin `replay`, `extraBufferCapacity = 4`, `BufferOverflow.DROP_OLDEST`). `RecetasApp.kt:440-444` lo recoge con `LaunchedEffect(activeFamilyId)`: cambiar de familia cancela inmediatamente el `showSnackbar` en pantalla o en espera tras el aviso indefinido de actualización, y el nuevo colector no recibe nada anterior. Verificado en `FamilyChangeScreenTest.loApuntadoEnUnaFamiliaNoSeAnunciaEnLaSiguiente` y mutación `f1`. |
| **R320** | **Cerrado** | Desaparecen `pantry` y `openListNames`; `RecetasViewModel.kt:151-165` expone `household: StateFlow<Household?>` combinando `observeStock(familyId)` y `openListNames(familyId)` bajo la misma `familyId` (filtrando productos ya comprados). `RecipeDetailScreen.kt:190` descarta cualquier valor cuya `familyId` no coincida con `recipe.familyId`, tratándolo como sin leer. Verificado en `RecetasViewModelTest`, `RecipeDetailScreenTest.laDespensaDeOtraFamiliaNoCuentaEnEstaReceta` y mutaciones `c11`, `f2`, `f15`. |
| **R321** | **Cerrado en lo sustancial (ver reserva H274)** | `Repositories.kt:1663-1671` añade `ShoppingListRepository.addToListOrNew`, que comprueba `allowed()` (familia activa, cuenta y rol `OWNER`/`ADMIN`) dentro de `transactor.run`, ejecuta creación de lista y alta de producto en la misma transacción y fuerza rollback con `check(added || listId != null)` si el producto no se guarda. Al salir, `RecetasViewModel.kt:960-962` vuelve a comprobar `sameOwner()` y `allowed()` antes de confirmar. Verificado con Room real en `ConcurrentEditSyncTest`, en `RecetasViewModelTest` y en mutaciones `f3`–`f5`, `f10`. Queda el borde teórico sin suspensión documentado en H274. |
| **R322** | **Cerrado** | `RecetasViewModel.kt:1416, 1439, 1465, 1535` registra `toldAt[section]` al enviar `markSectionSeen` y exige `(toldAt[section] ?: 0) < asked` antes de reenviar desde `applyActivitySnapshot`, limpiándolo al cambiar de familia en `stopChatBadge()`. Una segunda pulsación sin novedades ya no dispara una confirmación duplicada por una respuesta anterior en vuelo. Verificado en `RecetasViewModelTest` (`lo que ya se dijo que se ha visto no se repite` y el nuevo `lo que llega mientras se pregunta no se da por visto sin abrirlo`) y mutaciones `f6`, `c7`. |
| **R323** | **Cerrado** | `RecetasViewModel.kt:1239-1267` valida `isActive(familyId)`, `account() == account` y `ratedRecipeId == recipeId` tanto en `loadRatings` como en `submitRating`. Verificado en `RecetasViewModelTest.una valoracion que se guarda tarde no sale en otra receta` y mutaciones `f7`–`f9`. (`deleteRating`, anterior e intacta, solo filtra por `ratingId` único.) |

---

## Hallazgos (ronda 3)

### H274 — Media (introducido por este cambio, aplazable a 6.2): `addToListOrNew` relee la familia activa al crear la lista en lugar de usar la de la receta
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1663-1671` (en relación con `1599-1607` y `1643-1655`) y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:955-977`.
- **Escenario concreto:**
  1. Una persona con rol `ADMIN`/`OWNER` en las familias A y B pulsa «+ Lista» en una receta de A cuando A no tiene ninguna lista abierta (`listId == null`).
  2. `addToListOrNew` entra en `transactor.run` (hilo de transacción de Room) y `if (!allowed())` (`1666`) devuelve `true` porque `sessionStore.familyId` aún es A.
  3. Entre la línea `1666` y la llamada a `sessionStore.formOwner()` dentro de `createList(newListName)` (`1600`), el hilo principal ejecuta un cambio de familia (p. ej. cambio automático de `loadFamilyInfo()` tras una expulsión) y cambia `sessionStore.familyId` a B.
  4. Como `createList` no recibe la familia ni el `FormOwner` de la receta sino que relee `sessionStore.formOwner()`, inserta la lista nueva en **B**; acto seguido `addItem` también relee `sessionStore.familyId` (`1644`, ahora B), encuentra esa lista y guarda en B el ingrediente de la receta de A, que después se sincroniza con B.
  - Cuando `listId != null` el fallo no se produce porque `liveList(listId, familyB)` rechaza la lista de A. La ventana entre `1666` y `1600` no tiene ningún punto de suspensión ni E/S, por lo que su probabilidad real es muy baja y no bloquea esta ronda, pero conviene cerrarla por diseño igual que ya hacen `StockRepository.create` y `FamilyNoteRepository.create`.
- **Propuesta mínima:** Aplazable al sprint 6.2 (junto a R25/R26). Pasar `familyId` (o `FormOwner`) a `addToListOrNew` y crear/añadir explícitamente contra esa familia —sin releer `sessionStore.familyId` para elegir el destino—, o comprobar `check(allowed())` antes de confirmar la transacción.

### H275 — Baja (introducido por este cambio, aplazable): Las filas desplegadas de desayuno y merienda en el menú reservan 54 dp vacíos a la derecha
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/MenuScreen.kt:214` (visible en `capturas/menu-1.5x.png`).
- **Escenario concreto:** En `DayRow`, la fila de desayuno y merienda usa `Modifier.padding(start = 42.dp, end = 54.dp)` igual que la cabecera `Comida / Cena` (`126`), que deja sitio al `IconButton` de `48.dp` + `6.dp` de separación de la fila principal. Sin embargo, las filas desplegadas no tienen botón a la derecha: en `capturas/menu-1.5x.png` (sábado 26, «Desayuno») se aprecia una franja vacía a la derecha de «Tostada / s» que fuerza a partir la palabra en dos líneas pese a haber espacio libre dentro del marco de la pizarra.
- **Propuesta mínima:** Aplazable a una tarea posterior. Reducir el margen derecho de `MenuScreen.kt:214` (p. ej. `end = 8.dp`), manteniendo `end = 54.dp` solo en la cabecera `Comida / Cena` (`126`).

### H276 — Baja (introducido por este cambio, aplazable a 3.1): En horizontal con letra al doble en móvil compacto, los botones de `TimerRing` pueden quedarse cortos de ancho
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/CookingScreen.kt:217-220, 375-393`.
- **Escenario concreto:** En vertical (`capturas/reloj-2x.png`, `w320dp`), los dos botones «+ 1 min» y «Empezar» caben completos en una línea. En horizontal (`CookingScreen.kt:217`), la columna derecha del reloj tiene `weight(1f)` frente a `1.5f` (~231 dp útiles en un teléfono de 640 dp girado). Los rellenos (`16.dp × 4`), iconos (`19.dp × 2`) y espacios (`6.dp × 2 + 10.dp`) suman `124 dp`; con letra al doble (`2x`), «1 min» sin `autoSize` ocupa ~`70 dp` y deja ~`37 dp` para el segundo botón, donde el mínimo `8.sp` de `TextAutoSize.StepBased` se escala a `16 dp` (~`65 dp` de ancho para «Empezar» u «Otra vez»), pudiendo recortar el texto.
- **Propuesta mínima:** Aplazable al sprint 3.1 (que trabaja la rotación del modo cocina). Aplicar `Modifier.weight(1f, fill = false)` y `autoSize` también a `"1 min"`, o reducir el relleno horizontal de `ChalkButton` / permitir salto a dos filas cuando la columna sea estrecha, y añadir una prueba de `TimerRing(StepTimer(300), 148)` en ancho de columna horizontal a `2x`.

---

## Respuesta sobre el ámbito

- **Claridad, lector de pantalla y letra grande:** Lo cambiado en la ronda 3 es limpio, directo y legible en español natural. Con lector de pantalla, la valoración media y el estado de despensa en los ingredientes ya no se repiten (H272 cerrado) y los avisos de compra con nombre de lista se retiran al cambiar de familia. Con letra grande, `reloj-2x.png`, `cocina-2x.png`, `familia-2x.png` e `ingredientes-2x.png` se leen sin solapes ni recortes, salvo el margen sobrante en `menu-1.5x.png` (H275) y el borde en horizontal del reloj (H276). En `menu-1.5x.png` (`Croquet / as`, `Ensalad / a`, `Tostada / s`) e `ingredientes-2x.png` (`Mantequ / illa`) no aparecen guiones porque Robolectric carece de diccionarios de partición de español; sigue pendiente validar `Hyphens.Auto` y TalkBack en un móvil real.
- **Alineación con `DESIGN.md` e inspección de `capturas/`:**
  - `reloj.png` y `reloj-2x.png`: pizarra oscura con marco de roble, aro en oro de tiza, cifras alineadas (`lnum, tnum`) y desgaste de tiza sobre el reloj, tamaño y centrado idénticos a `1x` y `2x`, y botones «+ 1 min» y «Empezar» íntegros en una línea.
  - `cocina-2x.png`: «Anterior» y «Siguiente» encogen limpiamente en una sola línea a `2x` sin corte ni desborde. *(Nota de captura, no de la app: la flecha `←` aparece oscura porque la captura aislada no envuelve `CookButtons` en `LocalContentColor provides board.chalk`, que `CookingScreen.kt:207` sí provee en ejecución real.)*
  - `menu.png` y `menu-1.5x.png`: pizarra semanal enmarcada, hoy recuadrado a pulso en oro, huecos discontinuos y jerarquía fieles a `DESIGN.md` (con la observación menor H275).
  - `ingredientes.png`, `ingredientes-2x.png` e `ingredientes-noche.png`: contraste claro y oscuro muy bueno, círculos continuos/discontinuos, fracciones (`¼ l`), `+ Lista` en verde pizarra / menta y tachado de tiza fieles a `DESIGN.md`.
  - `familia.png` y `familia-2x.png`: fichas de papel con canto de hojas (`paperCard`) sobre kraft, insignias en oro con texto en tinta, y apilado vertical limpio a `2x`.
- **Coherencia documental (`CONTINUAR.md`, `DESIGN.md`, `docs/roadmap.md`, `HANDOFF.md`):** Los cuatro documentos coinciden con el código de `e7d2e40`:
  - `CONTINUAR.md:7579-7589` describe con exactitud los cinco apartados, las pantallas migradas, las correcciones de «+ Lista» y del reloj de cocinar, lo pendiente y que no saca versión.
  - `DESIGN.md` concuerda en paleta, tipografía, regla del oro (con la excepción documentada de los dibujos de tiza), suelo del 47 % de `chalkWriting()`, tachado de 240 ms y componentes de Android.
  - `docs/roadmap.md:44-50` refleja con precisión el alcance cubierto (`8.0b` a `9.3` y perfil), las piezas aplazadas a `9.4` (entrada, ayuda, bienvenida, selector de tema, búsqueda global), la permanencia de Miembros en Perfil en Android y el nivel H.
  - `HANDOFF.md` coincide con el código, los commits de `log.txt`, los recuentos reales (`589` pruebas, `62/62` mutaciones), los aplazados y las pruebas físicas no ejecutadas.

---

## Validación

### Ejecutada en esta revisión (solo lectura)
- Revisión completa de `diff-correccion.patch` (969 líneas) entre `5f246b2` (ronda 2) y `e7d2e40` (ronda 3), contrastada con `ronda2-codex.md` y `ronda2-antigravity.md`.
- Lectura en `fuentes/` de los archivos tocados y de su contexto directo: `Repositories.kt`, `CookingScreen.kt`, `RecetasApp.kt`, `RecetasViewModel.kt`, `RecipeDetailScreen.kt`, `RecipeKitchen.kt`, `RecipeBookScreen.kt`, `RecipeBookPieces.kt`, `MainSections.kt`, `MenuScreen.kt`, `ProfileScreen.kt`, `PizarraPieces.kt`, `Pizarra.kt`, `AppTheme.kt`, `WeekBoard.kt`, `HelpContent.kt`, `ConcurrentEditSyncTest.kt`, `FamilyChangeScreenTest.kt`, `RecetasViewModelTest.kt`, `RecipeDetailScreenTest.kt`, `SpokenOnceTest.kt`, `SystemBarsTest.kt`, `AppThemeTest.kt`, `CONTINUAR.md`, `DESIGN.md`, `roadmap.md` y `HANDOFF.md`.
- Inspección visual directa de las 10 imágenes de `capturas/`: `reloj.png`, `reloj-2x.png`, `cocina-2x.png`, `menu.png`, `menu-1.5x.png`, `ingredientes.png`, `ingredientes-2x.png`, `ingredientes-noche.png`, `familia.png` y `familia-2x.png`.
- Comprobación de `log.txt`, `evidencia.json` (`commit: e7d2e401bfa7b35bdd6d369d94e03dce6314b8ca`, 48 `owned_paths` que cubren los 12 archivos de `diff-correccion.patch`, perfil `android` con `exit_code: 0`), recálculo manual de las 50 clases de `tests.txt` (**589 pruebas, 0 omitidas, 0 fallos, 0 errores**), `scan.txt` (Semgrep 0 hallazgos; TruffleHog 3 URI de ejemplo no verificadas, 0 bloqueantes) y `mutaciones/errores.mjs` + `mutaciones/resultados.txt` (**62/62** mutaciones detectadas tras añadir la prueba de `c7` y actualizar `c11`).
- Revisión estática de aislamiento entre familias/cuentas, permisos y concurrencia en las rutas añadidas y modificadas.

### No ejecutada
- Sin ejecución de comandos, Gradle, compilación, pruebas unitarias, mutaciones ni escaneos independientes (revisión en solo lectura).
- Sin verificación directa de `android/app/build.gradle.kts` (`targetSdk = 36` declarado en el encargo para H273) ni de la huella SHA-256 de `evidencia.json` en disco (encargo sin comandos y lectura acotada a `C:/tmp/w7/.superpowers/revision-63r3/`).
- Sin comprobación en teléfono real, con TalkBack, con diccionarios reales de `Hyphens.Auto` ni en Android 15 o posterior (también sin ejecutar por el implementador, declarado en `HANDOFF.md`).
- Sin ejecución automatizada de `owasp-compliance-checker` (no disponible en esta sesión).

No se han modificado archivos, realizado commits ni lanzado subagentes.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
