Commit: 2cd58030d51507e20602cf6ccf75929c627f3519
Evidencia-SHA256: 327da6694ef24b5b247b0a93866e12d938a64e8bd52713fbbb1a9f5918e58fef
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

Perfil efectivo acorde con el recomendado (`gemini-4-neon` `xhigh` en `docs/operations/modelos-multiagente.md`). Revisión en solo lectura sobre el rango `669ed1e806d0d625c78757e7c8a3eb1d0a481bc8..2cd58030d51507e20602cf6ccf75929c627f3519` (solo rutas de Android).

---

## Resumen de decisión: qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar (ronda actual):** **H28** (Alta) y **H29** (Alta), ambos introducidos por este cambio en la sincronización de recetas y con impacto directo en pérdida silenciosa de cambios concurrentes en campos distintos y estado pendiente zombi en Room. Se recomienda aprovechar el mismo ajuste para corregir **H30** (Media, 1 línea en el formulario) y **H32** (Media, consistencia documental y compuerta de publicación en `docs/roadmap.md`).
- **Puede ir a una tarea posterior:** **H31** (Media, ocultar la escritura en UI de recetas a `MEMBER` y cubrir el aviso tras 403 sin red), **H33** (Baja, pulido de mensajes y formato numérico en el formulario) y **H34** (Baja, borrado tras respuesta perdida en `RecipeRepository.delete`, alineable con R6 en Sprint 2.2).

---

## Hallazgos

### H28 · Alta · Introducido por este cambio · Impide aprobar
**Editar solo ingredientes o pasos (o guardar sin cambios) marca sucia la cabecera de la receta y descarta en silencio una edición concurrente de título/descripción/tiempos si sincroniza primero**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:556-579` (`RecipeRepository.update`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:850-854,959-967` (`applyPullPage` y `readPendingBatch`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:62-68,93-99,353-366` (`findPending` y `PendingSyncDao`)
  - Contraste en servidor (sin cambios): `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:461-462,518-527,571,613`
- **Escenario concreto:**
  1. Receta `r-1` sincronizada en dos móviles (`syncVersion = 1`, título «Tarta», ingrediente «Harina»).
  2. Persona A, sin red, solo añade el ingrediente «Azúcar» (o edita un paso, o incluso abre la receta y pulsa «Guardar cambios» sin modificar nada). `RecipeRepository.update` siempre escribe `r-1` con `syncVersion = -1` y el mismo título «Tarta», porque `readPendingBatch` y `findPending` exigen `r.syncVersion <= 0` para subir ingredientes y pasos.
  3. Persona B, sin red, solo cambia el título a «Tarta de la abuela» (o la descripción, porciones, tiempos o dificultad), con `baseSyncVersion = 1`.
  4. **A recupera la red antes que B:** el push de A envía `r-1` (metadatos sin cambios, `baseSyncVersion = 1`) junto a «Azúcar». `SyncService.upsertRecipe` ejecuta `recipe.applySync(...)` y sube `r-1.syncVersion` de `1` a `2`.
  5. **B recupera la red después:** su push envía `r-1` («Tarta de la abuela», `baseSyncVersion = 1`), recibe **409 Conflict** y `recoverFromConflict` sobrescribe silenciosamente el cambio de B con el valor viejo de A («Tarta»).
  - Nótese la asimetría: si B sincroniza primero y A después, ambos cambios sobreviven (el único orden cubierto por `RecipeSaveTest.kt:202`); en el orden inverso, B pierde su edición **sin que ambos hayan tocado el mismo campo ni la misma fila**, lo que contradice el residuo declarado (*«si dos personas cambian el mismo campo o la misma fila, gana una sin aviso»*) y anula en Android el desacople de versión del servidor introducido en la PR #42 (`recipe.markContentChanged()`).
- **Propuesta mínima (solo Android, mismo patrón que `ShoppingListItemEntity`):**
  1. En `RecipeRepository.update`, solo escribir la fila de `recipes` (y marcarla sucia) si algún campo de cabecera ha cambiado respecto a `current`.
  2. Desacoplar `recipe_ingredients` y `recipe_steps` de `r.syncVersion <= 0`: en `Daos.kt`, cambiar `findPending` a `r.familyId = :familyId AND r.deleted = 0 AND ri.syncVersion <= 0` (y análogo en pasos), añadir ambos a `PendingSyncDao.observePending` filtrando `r.deleted = 0`, incluir `ingredients` y `steps` en `PendingBatch.isEmpty()`, y en `readPendingBatch` leer `findPending(familyId)` directamente (`SyncService.push` ya bloquea `recipeIds` desde `ingredients`/`steps` sin requerir la receta en `request.recipes()`, y `V22` ya garantiza en producción `syncVersion >= 1` en copias del servidor).
  3. Al confirmar o descargar el borrado de una receta (`applyPullPage` y `applyAcks`), liquidar su contenido pendiente con un `settleContentOfDeletedRecipe` equivalente a `settleItemsOfDeletedList` (lo que además permite retirar `editedRecipeIds` en `applyPullPage` y elimina el residuo declarado de salto desde 1.4.1).
  4. Añadir en `RecipeSaveTest` el caso simétrico: A solo edita un ingrediente/paso sin red y sincroniza **antes** que B (que cambió título/descripción sin red), verificando que ambos cambios llegan al servidor.

---

### H29 · Alta · Introducido por este cambio · Impide aprobar
**Ingredientes y pasos creados sin confirmar y eliminados antes de subir quedan como borrados pendientes zombi (`syncVersion = 0, deleted = true`) para siempre en Room**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:297` (`editedContent`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:850-854,1107-1117,1134-1138,1166-1187` (`applyPullPage`, `applyAcks` y `forgetDeletesUnknownToServer`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:78,108` (`RecipeIngredientDao` y `RecipeStepDao` sin `deleteById`)
  - Contraste en servidor: `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:539-541,580-582`
- **Escenario concreto:**
  1. Sin red, la usuaria crea una receta con «Harina» y «Sal» (o añade «Sal» a una receta existente; «Sal» tiene `syncVersion = 0`).
  2. Antes de sincronizar (sin respuesta perdida previa), vuelve a editar la receta y quita «Sal». `editedContent` guarda «Sal» con `deleted = true, syncVersion = 0L`.
  3. Al sincronizar, el push envía «Sal» (`deleted = true, baseSyncVersion = null`). Como el servidor nunca conoció esa fila, `SyncService.upsertIngredient` devuelve `Optional.empty()` (no hay ACK).
  4. `applyAcks` solo invoca `forgetDeletesUnknownToServer` para `shoppingLists` y `shoppingListItems`; «Sal» no se limpia y permanece en `recipe_ingredients` con `deleted = true, syncVersion = 0L` indefinidamente.
  5. Consecuencias: cada edición futura de esa receta vuelve a enviar el borrado fantasma en `sync/push`; y en cualquier 409 futuro sobre la cabecera de esa receta, `applyPullPage` la incluye en `editedRecipeIds` solo por esa fila zombi, re-ensucia la receta y dispara una subida redundante que incrementa su versión en el servidor. (Además, al aplicar H28, esa fila zombi dejaría `hasPending()` permanentemente activo si no se limpia.) Ninguna de las 15 pruebas de `RecipeSaveTest` cubre quitar un ingrediente/paso que nunca llegó al servidor.
- **Propuesta mínima:** Añadir `deleteById(id: String)` en `RecipeIngredientDao` y `RecipeStepDao`, ampliar `forgetDeletesUnknownToServer` en `applyAcks` para eliminar los ingredientes y pasos enviados con `deleted = true && syncVersion == 0L` que no vuelvan en el ACK y sigan intactos en Room (igual que listas y productos de la compra), y añadir una prueba en `RecipeSaveTest` que verifique que tras sincronizar no quedan filas pendientes ni se reenvía el borrado en ediciones posteriores.

---

### H30 · Media · Preexistente agravado por este cambio · Recomendado en esta ronda
**Con el título vacío al final de un formulario largo, «Guardar» no muestra ningún mensaje visible ni limpia un error anterior**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeFormScreen.kt:290-300`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/RecipeInput.kt:34`
- **Escenario concreto:**
  1. Al crear una receta o editar una larga con varios ingredientes y pasos, la usuaria llega al botón «Guardar» (al final del `LazyColumn`) con el campo «Título *» vacío y fuera de pantalla arriba.
  2. Al pulsar «Guardar», la línea 300 solo marca `titleError = true` y hace `return@Button` sin rellenar `error`. El mensaje nuevo `"Escribe un título para la receta."` de `RecipeInput.kt:34` nunca se alcanza desde el formulario.
  3. Junto al botón no aparece explicación alguna (o, si había un error previo de porciones o cantidad, ese mensaje obsoleto permanece visible mientras el bloqueo real es el título). La usuaria percibe que el botón no responde.
- **Propuesta mínima:** En `RecipeFormScreen.kt:300`, asignar también `error = "Escribe un título para la receta."` (o delegar el texto a la misma validación) y opcionalmente desplazar el `listState` al campo de título.

---

### H31 · Media · Preexistente + comportamiento nuevo sin red · Puede ir a una tarea posterior
**Quien no administra la familia (`MEMBER`) puede abrir y rellenar todo el formulario; con red ve dos avisos contradictorios y sin red nunca llega a saber que su receta no se compartió**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeScreens.kt:244,296,467-474` (preexistente: no consulta `viewModel.isAdmin`)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:148-150,199,834-846,972-989` (nuevo)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncWorker.kt:91-95` (preexistente)
- **Escenario concreto:**
  1. **Con red:** un miembro `MEMBER` (que sí ve «Nueva receta» y «Editar», a diferencia de las listas de la compra) rellena toda la receta y pulsa guardar. El formulario se cierra y aparece la snackbar `"Receta creada"` / `"Receta actualizada"`; segundos después `syncSoon` recibe 403 y emite `FORBIDDEN_RECIPE` (`"Solo quien administra la familia puede cambiar las recetas. Lo que has guardado se queda solo en este móvil."`), contradiciendo el primer aviso.
  2. **Sin red:** ve `"Receta creada"` / `"Receta actualizada"` y `syncSoon` calla el fallo de red. Cuando vuelve la conexión, `SyncWorker` recibe 403 y termina con `Result.success()` en silencio: la persona nunca se entera de que su receta no llegó a la familia, y si era una edición, la perderá en silencio en cuanto un administrador modifique esa receta.
- **Propuesta mínima:** En una tarea M posterior (manteniendo `FORBIDDEN_RECIPE` en `syncSoon` como respaldo por si el rol cambia en el servidor), ocultar en `RecipeScreens.kt` las acciones de crear, editar y eliminar cuando `!isAdmin` (como ya hace la compra). Si se aplaza, reflejar explícitamente este residuo en `HANDOFF.md`.

---

### H32 · Media · Introducido por este cambio · Recomendado en esta ronda
**`docs/roadmap.md` y `HANDOFF.md` no reflejan el requisito previo de servidor para el aviso de novedades ni el estado exacto del formulario y sus residuos**

- **Ubicación:**
  - `docs/roadmap.md:18-23,29-42`
  - `HANDOFF.md:15-16,22-26`
- **Escenario concreto:**
  1. `docs/roadmap.md` no recoge en ningún sprint ni en las notas el arreglo de servidor (`SyncService.push` -> `FamilyActivityService`) necesario antes de publicar la siguiente versión de Android; como `HANDOFF.md` se sobrescribe en el siguiente sprint, existe riesgo operativo alto de publicar la 1.6.0 dejando a la familia sin avisos de novedades de recetas desde Android.
  2. `docs/roadmap.md:22` (Sprint 3.2) sigue listando «no cerrar el formulario antes de guardar» en singular, sin aclarar que el formulario de recetas ya quedó resuelto en el 2.1 y que solo quedarían despensa/notas (`RecetasViewModel.kt:997-1039`).
  3. `HANDOFF.md:16,22-24` afirma «Solo sube lo que cambió» (inexacto mientras persistan H28 y H29), describe el residuo de concurrencia como limitado al «mismo campo o misma fila» (inexacto mientras persista H28) y omite el residuo de `MEMBER` que sí declara el encargo.
- **Propuesta mínima:** Registrar en `docs/roadmap.md` la tarea H de servidor (`SyncService.push` -> actividad familiar) como requisito previo a publicar la próxima versión de Android, precisar en Sprint 3.2 qué formularios siguen pendientes y alinear `HANDOFF.md` con el código tras resolver H28 y H29.

---

### H33 · Baja · Mixto (2 nuevos, 1 preexistente) · Puede ir a una tarea posterior
**Pequeñas fricciones de claridad en mensajes y formato de cantidades del formulario**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeFormScreen.kt:308-311` + `RecetasViewModel.kt:95,104` (nuevo): escribir una cantidad negativa (p. ej. `-2`) hace que `parseQuantity` devuelva `null` y muestra `"La cantidad debe ser un número, por ejemplo 1,5"` en vez de `"La cantidad de un ingrediente debe ser mayor que cero. Si no la sabes, déjala vacía."` (`RecipeInput.kt:43`), que sí sale con `0`.
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/RecipeInput.kt:45-46` (nuevo): si la unidad supera 40 caracteres, el aviso menciona `"ni su nota de 255"`, aunque el formulario de Android no tiene campo editable para la nota del ingrediente.
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecipeFormScreen.kt:86` (preexistente, tocada en el diff): `it.quantity?.toString()` precarga enteros y decimales como `4.0` o `1.5` con punto y ceros sobrantes, en contraste con `RecipeScreens.kt:552` y con la aceptación de coma al escribir.
- **Propuesta mínima:** Separar en `RecipeFormScreen.kt` el parseo numérico de la comprobación `> 0` para que `-2` muestre el mensaje de `RecipeInput.problem()`; dividir en `RecipeInput.kt` el aviso de unidad (> 40) del de nota (> 255); y formatear la cantidad inicial sin `.0` sobrante.

---

### H34 · Baja · Preexistente con superficie ampliada · Puede ir a una tarea posterior (Sprint 2.2)
**Borrar una receta recién creada cuya subida perdió la respuesta la hace reaparecer al volver a sincronizar**

- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:236-260,611-629` (`deleteRow` y `RecipeRepository.delete`).
- **Escenario concreto:** El comportamiento de `deleteRow` existía antes (y está documentado en `CONTINUAR.md:7372`), pero antes solo afectaba a altas sin red. Al pasar **todas** las altas de recetas a `syncVersion = 0L`, si una subida se acepta en el servidor pero se pierde la respuesta y la persona borra la receta antes del siguiente pull, `deleteRow` ejecuta `forget()` (borrado duro solo en Room) sin encolar un tombstone, y la receta reaparece en el siguiente pull — a diferencia de lo ya resuelto en `ShoppingListRepository.deleteList` y en ingredientes/pasos dentro de `editedContent`.
- **Propuesta mínima:** Alinear `RecipeRepository.delete` con `ShoppingListRepository.deleteList` (marcar `deleted = true` conservando `syncVersion = 0L` y limpiar en `forgetDeletesUnknownToServer` si el servidor no la conocía) en el Sprint 2.2 junto a R6.

---

## Valoración del resto de puntos del ámbito

1. **Qué ve la familia (con red, sin red, sin permiso):**
   - **Con red (administrador):** guardado inmediato en Room, cierre del formulario solo cuando se ha guardado, snackbar «Receta creada»/«Receta actualizada» y subida inmediata vía `syncSoon`, sin duplicación ante cortes ni doble toque (`saving` bloquea toques en el mismo frame).
   - **Sin red (administrador):** misma experiencia fluida; la receta completa (incluidos ingredientes, pasos y notas existentes) queda visible al instante y `PendingSyncDao` programa `SyncWorker` para subir al volver la red. (Con el matiz de H29 si se elimina un ingrediente/paso antes de su primera subida, y H28 si otra persona edita la cabecera en paralelo.)
   - **Sin permiso (`MEMBER`):** mejora respecto al comportamiento anterior (antes un 403 en `create`/`update` caía en silencio al fallback offline sin avisar nunca), pero persiste el doble aviso contradictorio con red y el silencio tras 403 en segundo plano sin red (H31).
2. **Mensajes del formulario:** en general son claros, directos y en español sin jerga técnica, y aparecen justo encima del botón de guardar (donde la persona está mirando). Excepciones: título vacío sin mensaje visible junto al botón (H30) y los tres matices menores de H33.
3. **Edición concurrente por dos personas:**
   - **Con el formulario abierto:** `editedContent` y `edited()` conservan bien campos de cabecera, cambios, altas y borrados ajenos no tocados, y recrean como nueva una fila editada sobre algo que otro borró. Como detalle esperado y documentado, lo añadido entretanto queda al final y el orden visible del formulario prevalece sobre un reordenado ajeno simultáneo; es razonable y no pierde datos.
   - **Sin red (ambas personas editan offline):** el desacople funciona cuando quien cambia la cabecera sincroniza antes que quien cambia ingredientes/pasos, pero falla de forma asimétrica en el orden contrario (H28).
4. **Privacidad entre familias y dispositivos compartidos:** correcta en el alcance del cambio. `create` exige `sessionStore.familyId`; `update` exige `recipe.familyId == familyId` y `findByIdForFamily`; `editedContent` opera únicamente sobre `live` de esa receta y nunca puede escribir sobre filas de otra familia; `findPending` en DAO filtra por `r.familyId`; `logout()` invalida `cacheGeneration`, vacía Room y cancela el worker pendiente; `SyncService.push` mantiene `requireEditor` y aislamiento por `familyId`. (R25 sigue acotado al Sprint 6.2.)
5. **Decisión pendiente sobre el aviso de novedades (`SyncService.push`):**
   - **Es aceptable dejarlo para una tarea H de servidor aparte** para no mezclar un despliegue automático a producción en Hetzner dentro de un sprint solo Android, **siempre y cuando** se fije como compuerta obligatoria antes de publicar la siguiente versión de Android y quede registrado en `docs/roadmap.md` (H32).
   - **Riesgo:** sin riesgo de seguridad ni pérdida de datos; si se olvida antes de publicar el APK, es una regresión visible de UX: el 100 % de altas y ediciones de recetas desde Android dejará de encender el aviso de novedades en los demás miembros (antes sí lo hacía con red vía `RecipeService`). Al implementarlo en servidor conviene además no emitir avisos en reintentos idempotentes o filas descartadas (p. ej. `isResentCreateOfDeleted`) y valorar registrar también stock y notas subidos por sync.
6. **Proporcionalidad de la solución:** bien proporcionada en conjunto (mismo patrón Room-first de la compra, retirada de 4 llamadas REST y 6 DTO sin uso, `RecipeInput.kt` claro y 15 pruebas realistas contra Room en memoria). La única fricción de diseño es mantener el acoplamiento heredado de ingredientes/pasos a `r.syncVersion <= 0`, que genera H28 y la lógica extra de `editedRecipeIds`; retirarlo (propuesta de H28) simplifica el diseño y lo alinea con la compra.
7. **Fidelidad documental:** `CONTINUAR.md:7458-7465` coincide con el estado del código; `docs/roadmap.md` y `HANDOFF.md` presentan los desfases detallados en H32.

---

## Validación ejecutada y no ejecutada

- **Ejecutado en esta revisión (solo lectura, sin ejecutar comandos ni modificar archivos):**
  - Lectura íntegra de `diff-tarea.patch`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json` y los archivos completos aportados en `fuentes/` (`Repositories.kt`, `RecipeInput.kt`, `RecipeFormScreen.kt`, `RecipeScreens.kt`, `RecetasViewModel.kt`, `RecetasApi.kt`, `ApiDtos.kt`, `Entities.kt`, `Daos.kt`, `SyncWorker.kt`, `SyncService.java`, `RecipeService.java`, DTOs de push del servidor, pruebas de repositorio/ViewModel, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`).
  - Verificación aritmética de `tests.txt`: 299 pruebas unitarias de Android, 0 fallos, 0 errores, 0 omitidas; `evidencia.json` vinculada al commit `2cd58030d51507e20602cf6ccf75929c627f3519` (`exit_code: 0`); `scan.txt` con 0 hallazgos en Semgrep y 0 secretos verificados en TruffleHog (3 falsos positivos en URLs de ejemplo `example.test`).
- **No ejecutado:**
  - En esta revisión en solo lectura no se han compilado módulos, ni ejecutado pruebas, ni levantado el emulador ni el escaneo de seguridad.
  - Según lo declarado en el encargo y `HANDOFF.md`, tampoco se han probado en el ciclo de implementación: dispositivo real, compilación `release`, reordenado en pantalla ni edición simultánea con dos móviles reales; además, en `RecipeSaveTest` faltan pruebas para los escenarios de H28 (orden simétrico) y H29 (quitar ingrediente/paso no subido sin respuesta perdida).
