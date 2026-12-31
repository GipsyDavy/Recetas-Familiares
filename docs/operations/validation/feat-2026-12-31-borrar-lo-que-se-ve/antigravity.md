Commit: 726d925089c65c4edf34f63b83e89f12b68d1572
Evidencia-SHA256: 7fbea8bbdc6fd564b91d726cb72c19674ba6ce4b312cbe7f94c5953e8af0d583
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon · xhigh]

**Tarea:** `feat-2026-12-31-borrar-lo-que-se-ve` (sucesora de `feat-2026-12-31-borrados-y-formularios`) · Ronda 1 de 3.

## 1. Dictamen sobre H304, H305, R384–R387 y la repetición del fallo al salir

- **R384 (Alta) — Cerrado.** `RecipeScreens.kt:119` recuerda la pregunta de borrado con `myRating` completo como clave (`var confirming by remember(myRating) { mutableStateOf(false) }`, una `data class` con `id`, `stars`, `comment` y `syncVersion`). Si llega otra valoración o cambia la existente desde otro dispositivo, la confirmación se cierra sin borrar; si vuelve a descargarse idéntica, permanece abierta (`DetailsAndDialogsTest.kt:840-856`, más dos mutaciones en `mutaciones/errores.mjs:96-97`). Comprobadas las otras cuatro confirmaciones de borrado: despensa (`StockScreens.kt:96,215-229`) y notas (`NotesScreens.kt:87,205-219`) guardan el objeto seleccionado y reinician al cambiar de familia; fotos (`RecipeDetailScreen.kt:287`, `RecipeScreens.kt:55-66`) tienen clave `photo.id` en `LazyRow`; receta (`RecipeBookScreen.kt:150-175`, `RecipeDetailScreen.kt:195,325-332`) vive vinculada a `currentRecipe` dentro de `AnimatedContent(targetState = selectedRecipe)` y `key(activeFamilyId)`.
- **R385 (Media) — Cerrado.** `RecetasViewModel.deleteRating` (`RecetasViewModel.kt:1312-1325`) recibe ahora `onDone` y `onError`, y `RatingsSection` (`RecipeScreens.kt:130,152,160`) lo envía por el mismo `Sending` que guardar: bloquea los botones y el formulario mientras espera, solo llama a `form::close` en éxito y muestra el error dentro del formulario (conservando lo escrito) o debajo de la valoración si el formulario estaba cerrado. Quedan dos detalles menores aplazables (**H306** y **H308**).
- **R386 (Media) y H304 (Baja) — Cerrados.** `Sending.leave` (`SharedComposables.kt:167-170`) avisa de inmediato si ya existía `problem`, además de guardar `tell` para errores posteriores. Esto cubre tanto la valoración que falla fuera de la vista en `LazyColumn` (o estando en modo cocina / edición) antes de salir de la receta como el cambio de nombre que falla detrás de `GlobalSearchScreen` (`Modifier.covered()`) o durante los 150 ms de `fadeOut` antes de salir de Perfil. Cancelar reinicia `Sending` (`ProfileScreen.kt:342`, `RecipeScreens.kt:103-106`) y no emite aviso al salir.
- **Sobre repetir al salir un fallo que ya se había visto — Decisión acertada.** Es un compromiso más sólido y sencillo que llevar la cuenta de si `FormProblem` se llegó a componer: con `Modifier.covered()` en `RecetasApp.kt:410-413`, `ProfileScreen` sigue compuesto detrás de la búsqueda aunque no se dibuje, así que un `LaunchedEffect` en `FormProblem` habría marcado erróneamente el fallo como «visto» y habría reabierto R386. Además, ni el nombre en Perfil ni la valoración en el detalle tienen diálogo de confirmación al salir sin guardar (`HANDOFF.md:36`): si la persona abandona la pantalla sin pulsar «Cancelar», recordar una vez en el `Snackbar` que no se guardó es preferible a callar un fallo que no vio. El único roce menor aparece al fallar el borrado de una valoración con el formulario cerrado, donde no hay botón «Cancelar» (**H306**).
- **R387 (Baja) — Cerrado** en valoraciones (`RecipeScreens.kt:144`: `enabled = !form.open && !sending.inProgress`). Queda el botón análogo en el cambio de nombre de Perfil (**H307**, anterior al rango).
- **H305 (Baja) — Cerrado.** `showMessage` se sustituye por `RecetasViewModel.teller()` (`RecetasViewModel.kt:713-716`), que captura `account()` (tupla con `userId`, `cacheGeneration` y `session`) al abrir Perfil o la receta y descarta el aviso si al emitirlo hay otra sesión o persona. `deleteRating` (`RecetasViewModel.kt:1313,1317`) comprueba igualmente `account() != account` antes de modificar `_recipeRatings`, cerrar el formulario o emitir `«Valoración eliminada»`. Mantener los avisos al cambiar solo de familia dentro de la misma cuenta es seguro: es la misma persona y los literales son genéricos (no nombran receta ni familia).
- **Memoria de las pruebas (`android/app/build.gradle.kts:76`):** `all { it.maxHeapSize = "1g" }` afecta solo a `unitTests` en JVM (sin efecto en el APK debug/release, dependencias, firma ni R8) y se acompaña de la corrección de la retención en MockK en `DetailsAndDialogsTest.kt:105-106`.

---

## 2. Qué entiende la persona al borrar su valoración con mala conexión

- **Diálogo previo y protección ante cambios remotos:** al pulsar «Eliminar» aparece `«¿Eliminar tu valoración?»` (`«Se borrarán tus estrellas y tu comentario.»`). Si entretanto llega desde otro dispositivo otra valoración suya o la misma editada, el diálogo se cierra solo para evitar borrar algo que no había visto.
- **Mientras el servidor tarda:** al confirmar se cierra el diálogo, se deshabilitan «Editar» y «Eliminar» (y, si el formulario de edición estaba abierto, las estrellas, el comentario, «Guardar» y «Cancelar») y aparece `«Enviando…»` debajo de la valoración o junto a los botones del formulario, con `BringIntoViewRequester` y región viva cortés (`FormProblem`). No es posible duplicar la petición ni pisar el estado.
- **Si falla:** la valoración sigue intacta; si había un borrador abierto en edición, no se pierde; aparece `«No se pudo eliminar la valoración»` y se reactivan los botones para reintentar o pasar a «Editar» (que limpia ese error). Si se había desplazado hacia arriba o salido de la receta antes de la respuesta, el fallo no se pierde y sale una sola vez en el aviso general, sin aparecer a otra cuenta que entre después.
- **Si triunfa:** desaparece su valoración, se cierra el formulario si estaba abierto y sale `«Valoración eliminada»`.
- **Matices menores de comprensión:** véanse **H306** (el texto `«Enviando…»` al borrar y la repetición al salir sin «Cancelar» cuando el formulario estaba cerrado) y **H308** (caso límite entre dispositivos si la valoración ya desaparece mientras el borrado sigue en curso).

---

## 3. Dictamen del rango completo (`e0291bd..726d925`) y coherencia documental

- **Aislamiento familiar y seguridad:** solo cambia Android (`ui/`, `build.gradle.kts` solo para `unitTests` y pruebas) y documentación; no toca servidor, migraciones, contratos, firma, dependencias ni CI. No se introducen fugas entre familias ni regresiones de autorización: la búsqueda global usa flujos filtrados por `activeFamilyId` (`collectOf`); los diálogos y editores de Compra se cierran al perder `canEdit` (`R349`); `FormOwner` sigue protegiendo altas en despensa, notas y recetas; invitar mantiene anti-enumeración en éxito, error y texto de ayuda (`H295`); `LocalUnfinished` se aísla por instancia de `RecetasApp` (`R378`); `teller()` y `deleteRating` impiden avisos cruzados entre cuentas o sesiones (`H305`).
- **Usabilidad, pérdida de datos y accesibilidad:** las cinco confirmaciones de borrado funcionan y devuelven la tarjeta deslizada al cancelar; la búsqueda global abre el elemento pulsado aunque un filtro lo oculte, recibe foco al abrirse, oculta visual, táctil y semánticamente el apartado de debajo (`Modifier.covered()`) y exige dos letras antes de buscar; `LeaveFormOnBack` protege los formularios a medias ante cambio de apartado, perfil y búsqueda, bloqueando la salida mientras se guarda una receta (`H288`); Compra conserva lista y borrador al consultar el Menú (`R329`); editar mensajes del chat conserva lo añadido durante el guardado y no se bloquea por la cola de avisos (`R336`, `R373`, `R377`); un chat privado tardío no pisa lo empezado en Perfil ni reaparece tras salir (`R337`, `R376`); `CookingSteps` mantiene los pasos visibles si llegan vacíos (`R371`); y los formularios con motivo local tienen desplazamiento y `LiveRegionMode.Polite` (`H150`, `H152`, `H298`, `H299`).
- **Coherencia de `HANDOFF.md`, `CONTINUAR.md` y `docs/roadmap.md`:**
  - `docs/roadmap.md:24` refleja el sprint 3.2 con nivel **H** y un alcance fiel a lo implementado.
  - `CONTINUAR.md:7609-7620` describe con exactitud el comportamiento del código en `726d925` (incluidos el borrado con espera, el cierre de la confirmación si cambia la valoración, el aviso al salir con fallo sin resolver, los arreglos de revisión y lo no probado en dispositivo real, TalkBack ni Android 15+).
  - `HANDOFF.md:1-43` concuerda con la rama, el rango (`e0291bd..726d925`), la sucesión de `feat-2026-12-31-borrados-y-formularios`, los arreglos de R384–R387 y H304–H305, el cambio de `maxHeapSize`, los residuos declarados y las cifras de validación (`761` pruebas, `0` fallos, `122/122` mutaciones, escaneo `OK`). *(Detalle menor sin impacto: `HANDOFF.md:38` no repite explícitamente «Android 15 o posterior» en su línea de sin probar, pero sí consta en `CONTINUAR.md:7620`.)*

---

## 4. Hallazgos

### H306 — Baja · Al fallar el borrado de una valoración con el formulario cerrado no hay forma de descartar el aviso (que se repite al salir), y el estado en curso dice «Enviando…»
- **Origen:** **Introducido por este cambio** (`1ceadbde`, corrección de R385 y R386/H304).
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeScreens.kt:129-130, 152, 160`; `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/SharedComposables.kt:167-170, 179`.
- **Escenario concreto:**
  1. La persona abre una receta ya valorada (sin pulsar «Editar») y pulsa «Eliminar» → confirma con conexión lenta.
  2. Debajo de «Tu valoración» aparece `«Enviando…»` (y si tenía abierto el formulario de edición y pulsó «Eliminar», `«Enviando…»` sale dentro del formulario encima del botón «Guardar», lo que puede hacer dudar un instante de si se está guardando o eliminando).
  3. La petición falla y se muestra en rojo `«No se pudo eliminar la valoración»`.
  4. La persona lo lee, decide no insistir y sigue consultando o cocinando la receta. Como no hay botón «Cancelar» que reinicie `form.sending`, al salir de la receta (aunque hayan pasado varios minutos) `DisposableEffect(preparation)` ejecuta `sending.leave(tell)` y el `Snackbar` vuelve a repetir `«No se pudo eliminar la valoración»`.
- **Propuesta mínima:** Permitir un rótulo de progreso opcional en `FormProblem` (p. ej. `«Eliminando…»` para el borrado) y, si se quiere evitar la repetición tras desistir con el formulario cerrado, añadir una forma ligera de descartar el aviso o reiniciar `sending` al volver a interactuar con la receta. Aplazable.

### H307 — Baja · En Perfil, pulsar el lápiz «Editar nombre» con el editor ya abierto borra lo escrito y conserva el error anterior
- **Origen:** **Anterior al rango** en el restablecimiento de `editName` (`e0291bd` ya permitía pulsar el botón con `editing == true`); **acentuado levemente en este cambio** porque ahora `sendingName.problem` permanece visible si se pulsa tras un fallo.
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ProfileScreen.kt:311-318, 338-344`.
- **Escenario concreto:**
  1. En Perfil, la persona pulsa «Editar nombre», escribe un nombre distinto y pulsa «Guardar».
  2. Falla el guardado y aparece `«Error al actualizar el nombre»` bajo el campo.
  3. Como el icono superior «Editar nombre» solo comprueba `enabled = !sendingName.inProgress` (y no `!editing`), pulsar de nuevo ese icono ejecuta `editName = displayName ?: ""`, perdiendo lo escrito mientras el error anterior sigue en pantalla y sin reiniciar `sendingName` (es el caso simétrico de R387 en valoraciones).
- **Propuesta mínima:** En `ProfileScreen.kt:314`, cambiar `enabled = !sendingName.inProgress` por `enabled = !editing && !sendingName.inProgress`, igual que en `RecipeScreens.kt:144`. Aplazable.

### H308 — Baja · Si la valoración desaparece desde otro dispositivo mientras su borrado sigue en vuelo sin el formulario abierto, «Añadir valoración» queda habilitado y el cierre tardío puede pisar el formulario nuevo
- **Origen:** **Introducido por este cambio** (`1ceadbde`, al pasar `deleteRating` por `Sending` con `onDone = form::close`).
- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeScreens.kt:130, 136-139, 152`.
- **Escenario concreto:**
  1. La persona pulsa «Eliminar» sobre su valoración con el formulario cerrado y confirma; la petición `deleteRating` tarda (`sending.inProgress == true`).
  2. Mientras espera, llega una recarga de valoraciones sin `myRating` (porque ya se eliminó desde otro dispositivo).
  3. Al ser `myRating == null && !form.open`, desaparece `FormProblem` y aparece habilitado el botón `«Añadir valoración»` (`RecipeScreens.kt:138` no comprueba `!sending.inProgress`).
  4. Si la persona pulsa `«Añadir valoración»`, `form.start(null)` crea un nuevo `Sending` y abre el formulario; si la petición de borrado anterior termina en éxito idempotente, su `onDone = form::close` cerraría el formulario recién abierto. Si no abre el formulario y la petición devuelve error (404), el error queda oculto hasta salir de la receta.
- **Propuesta mínima:** Deshabilitar `«Añadir valoración»` mientras `sending.inProgress` sea verdadero (o comprobar `if (form.sending === sending) form.close()` en `onDone` del borrado). Aplazable por su bajísima probabilidad.

---

## 5. Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** **nada.** No hay hallazgos bloqueantes, altos ni medios abiertos.
- **Puede ir a una tarea posterior (y verificación manual antes de publicar versión):**
  - **H306**, **H307** y **H308** (los tres de severidad Baja).
  - Verificación manual antes de publicar en teléfono real, con **TalkBack** (exploración táctil sobre `GlobalSearchScreen` con `Modifier.covered()` y lectura de `FormProblem`), en Android 15 o posterior y en compilación `release`.

---

## 6. Validación ejecutada y no ejecutada

- **Revisado por este agente (solo lectura dentro de `C:/tmp/w32/.superpowers/revision-69/`, sin modificar archivos, sin ejecutar comandos y sin lanzar subagentes):**
  - `encargo-antigravity.md`, `ronda3-codex.md`, `ronda3-antigravity.md`, `diff-correccion.patch` (`047776c..726d925`), `diff-tarea.patch` (`e0291bd..726d925`), `log.txt`, `evidencia.json` (`commit` `726d925089c65c4edf34f63b83e89f12b68d1572`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `duration_ms: 337546`), `tests.txt` (suma verificada: `761` pruebas en `54` clases, `0` omitidas, `0` fallos o errores), `scan.txt` (Semgrep `0` hallazgos en 5 packs locales; TruffleHog `0` verificados y `3` URI de ejemplo conocidas fuera del cambio; resultado `OK`), `mutaciones/errores.mjs` y `mutaciones/resultados.txt` (`122/122` cazadas; según declara el encargo, las 122 se ejecutaron sobre `1ceadbde` y, tras ajustar el doble de `teller()` y `maxHeapSize`, se repitieron las 6 dependientes).
  - Lectura directa en `fuentes/` de `RecipeScreens.kt`, `RecipeDetailScreen.kt`, `RecipeBookScreen.kt`, `SharedComposables.kt`, `ProfileScreen.kt`, `RecetasViewModel.kt`, `RecetasApp.kt`, `GlobalSearchScreen.kt`, `NotesScreens.kt`, `StockScreens.kt`, `ChatSheet.kt`, `ChatScreen.kt`, `PrivateChatScreen.kt`, `MainSections.kt`, `ShoppingEditors.kt`, `RecipeFormScreen.kt`, `CookingScreen.kt`, `MainActivity.kt`, `build.gradle.kts`, `DetailsAndDialogsTest.kt`, `RecetasViewModelTest.kt`, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`.
- **No ejecutado ni verificado directamente por este agente:**
  - No se ejecutaron Gradle, compilaciones, pruebas, piloto oficial, mutaciones ni escáneres (revisión de solo lectura sin comandos); los resultados verificados proceden de las entradas aportadas en `C:/tmp/w32/.superpowers/revision-69/`.
  - `owasp-compliance-checker` no está disponible en este entorno; el análisis de seguridad y aislamiento familiar se realizó por inspección estática del diff y las fuentes, sin declarar conformidad automática de dicha herramienta.
  - No probado en teléfono real, con TalkBack, en Android 15 o posterior ni en compilación `release`; el recorrido en emulador (Android 13) es del 24-12 y anterior a la unión con el 3.1, H288, R329, R336, R337, R349 y las correcciones de revisión.

**Revisiones pendientes:** ronda 1 de Codex para `feat-2026-12-31-borrar-lo-que-se-ve`. Con su veredicto favorable y el gate en verde, puede abrirse la PR e integrarse conforme a la autorización vigente.

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**
