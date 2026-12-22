Commit: b47bf537556272f3a74b0d14b9de33924820729d
Evidencia-SHA256: 4d0562d5090ce0333aa75a00b8c3693427c037b42877e394caa2466b43e2252c
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

Perfil efectivo acorde con el recomendado (`gemini-4-neon` `xhigh` en `docs/operations/modelos-multiagente.md`). Revisión de ronda 2 en solo lectura sobre el rango `669ed1e806d0d625c78757e7c8a3eb1d0a481bc8..b47bf537556272f3a74b0d14b9de33924820729d` (solo rutas de Android), con contraste de la evolución desde la ronda 1 (`diff-ronda.patch`), los contratos reales del servidor (`SyncService.java`, DTOs de push) y la documentación operativa.

---

## Resumen de decisión: qué impide aprobar y qué puede ir a una tarea posterior

- **Qué impide aprobar:** **nada** (cero hallazgos Bloqueantes, Altos o Medios nuevos; todos los hallazgos que impedían aprobar o se recomendaron en la ronda 1 —**H28**, **H29**, **H30** y **H32**— quedan resueltos).
- **Reservas y qué puede ir a tareas posteriores:**
  - **Compuerta obligatoria antes de publicar la siguiente versión de Android (ya registrada):** completar el **Sprint 2.4** en el servidor (`docs/roadmap.md:22`) para que las recetas subidas por `sync/push` enciendan el aviso de novedades en los demás miembros de la familia.
  - **Diferidos de ronda 1 (ya registrados):** **H31** (Media, ocultar la edición a `MEMBER` en UI de recetas; sin sprint), **H33** (Baja, pulido de mensajes y formato numérico en el formulario; sin sprint) y **H34** (Baja, borrado de receta tras respuesta perdida; Sprint 2.2).
  - **Hallazgos nuevos de ronda 2 (todos Baja, ninguno impide aprobar):** **H35** (mensaje genérico «Prueba de nuevo» al guardar una *edición* tras cambio de familia con el formulario abierto), **H36** (desfase menor en `CONTINUAR.md:7464-7465` y nota histórica de la 1.4.2 en `docs/roadmap.md:52-53`) y **H37** (`observeAllIngredients` sin filtro `r.deleted = 0`, preexistente y levemente ampliado al quedar en Room ingredientes sin subir de recetas borradas).

---

## Seguimiento uno a uno de los hallazgos de la ronda 1

| ID | Severidad (R1) | Estado en `b47bf53` | Comprobación |
|---|---|---|---|
| **H28** | Alta | **Resuelto** | `RecipeRepository.update` (`Repositories.kt:584-595`) solo marca sucia la cabecera si `changed != current`. `RecipeIngredientDao.findPending`, `RecipeStepDao.findPending` (`Daos.kt:64-69,100-105`), `PendingSyncDao.observePending` (`Daos.kt:364-367`), `PendingBatch.isEmpty()` y `readPendingBatch` (`Repositories.kt:961,969-974`) tratan ingredientes y pasos como pendientes propios siempre que `r.deleted = 0`, y `applyPullPage` retira `editedRecipeIds`. Verificado contra `SyncService.java:337-363,530-617` (el servidor ya bloquea `recipeId` desde ingredientes/pasos y actualiza solo `updatedAt` con `markContentChanged()`). Cubierto por pruebas en ambos órdenes (`RecipeSaveTest.kt:181,291,309,324`, `UpgradeSyncTest.kt:89,104`) y en emulador. El caso de resurrección de contenido descartado tras un 409 en borrado local queda trazado como R33 en Sprint 2.3. |
| **H29** | Alta | **Resuelto** | `Daos.kt:79-80,115-116` añade `forgetUnsentDeletes` (`deleted = 1 AND syncVersion = 0`) y `applyAcks` (`Repositories.kt:1183,1190`) lo ejecuta sobre los borrados sin ACK. Cubierto por `RecipeSaveTest.kt:167` (`lo añadido y quitado antes de subir no deja restos`) y `RecipeSaveTest.kt:113` (respuesta perdida). |
| **H30** | Media | **Resuelto** | `RecipeFormScreen.kt:303-308` asigna `error = MISSING_RECIPE_TITLE` (`RecipeInput.kt:56`) junto al botón al fallar por título vacío, y `RecipeFormScreen.kt:131` lo limpia al escribir si `titleError` estaba activo. Cubierto por `RecipeFormRenderTest.kt:32-49` y verificado en emulador. |
| **H31** | Media | **Diferido (sin sprint)** | Se mantiene intencionadamente fuera de este sprint; ahora queda documentado en `HANDOFF.md:31` y `docs/roadmap.md:48-49`. |
| **H32** | Media | **Resuelto** | `docs/roadmap.md:22` incorpora el Sprint 2.4 como compuerta previa a la próxima versión de Android, `docs/roadmap.md:24` precisa el Sprint 3.2 y `HANDOFF.md:14-34` refleja el comportamiento real, los 315 tests y los residuos. Queda solo el fleco menor en `CONTINUAR.md` recogido en **H36**. |
| **H33** | Baja | **Diferido (sin sprint)** | Se mantiene fuera de este sprint; registrado en `HANDOFF.md:31` y `docs/roadmap.md:48-49`. |
| **H34** | Baja | **Diferido (Sprint 2.2)** | Programado en `docs/roadmap.md:20` junto a R6 y anotado en `HANDOFF.md:30`. |

---

## Hallazgos nuevos (ronda 2)

### H35 · Baja · Introducido por este cambio · Puede ir a una tarea posterior
**Al editar una receta con cambio de familia en segundo plano, el aviso sugiere «Prueba de nuevo» aunque el reintento nunca podrá guardar**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:134-136,557-568,574-580` (`RecipeRepository.create` vs `RecipeRepository.update`)
- **Escenario concreto:**
  1. Para **crear** una receta (R28), `RecipeRepository.create` comprueba `RecipeOwner` dentro de `transactor.run` y, si la familia activa cambió mientras el formulario estaba abierto (p. ej., tras `refreshFamiliesFromServer`), devuelve `OTHER_FAMILY_RECIPE` (*«Ya no estás en la familia en la que empezaste esta receta, así que no se ha guardado. Cancela y vuelve a crearla en la familia actual.»*).
  2. Si el mismo cambio de familia ocurre con el formulario de **edición** abierto, `RecipeRepository.update` protege correctamente el aislamiento (`if (recipe.familyId != familyId)` impide escribir en otra familia), pero lanza `NOT_SAVED_RECIPE` (*«No se ha podido guardar la receta. Prueba de nuevo.»*). La persona puede pulsar «Guardar cambios» repetidamente sin entender por qué falla ni que debe cancelar.
  3. Además, la comprobación de `familyId` en `update` ocurre antes de entrar en `transactor.run` (a diferencia de `create`, que valida `newRecipeOwner()` dentro de la transacción), aunque en `update` no hay fuga entre familias porque `findByIdForFamily(recipe.id, familyId)` siempre liga la escritura a `recipe.familyId`.
- **Propuesta mínima:** En una tarea posterior (p. ej., junto a R25 en Sprint 6.2 o en el pulido de textos de H33), mover la comprobación de familia activa dentro de `transactor.run` en `RecipeRepository.update` y devolver un mensaje específico para cambio de familia en edición (*«Ya no estás en la familia de esta receta, así que no se han guardado los cambios.»*) en lugar de `NOT_SAVED_RECIPE`.

---

### H36 · Baja · Introducido por este cambio (y una nota preexistente) · Puede cerrarse en el commit de cierre o tarea posterior
**`CONTINUAR.md` aún marca como «Por decidir» el Sprint 2.4 ya fijado en `docs/roadmap.md`, y `docs/roadmap.md` conserva una nota obsoleta sobre el borrador de la 1.4.2**

- **Ubicación:**
  - `CONTINUAR.md:7464-7465` (desfase tras añadir Sprint 2.4 en `902c8be`)
  - `docs/roadmap.md:52-53` (preexistente, anterior a esta tarea)
- **Escenario concreto:**
  1. `CONTINUAR.md:7464-7465` sigue indicando *«Por decidir antes de la próxima versión de Android: lo que sube la sincronización no enciende en los demás el aviso de novedades de recetas»*, cuando `docs/roadmap.md:22` y `HANDOFF.md:32-33` ya fijan la decisión como **Sprint 2.4** en el servidor antes de la próxima versión de Android.
  2. `docs/roadmap.md:52-53` aún afirma que *«La 1.4.2 de Android está firmada y en borrador»*, mientras `HANDOFF.md:11` y `CONTINUAR.md:7461` confirman que la 1.5.0 está publicada y ese borrador ya se borró.
- **Propuesta mínima:** Al actualizar `CONTINUAR.md` en el cierre del sprint 2.1, sustituir «Por decidir» por la referencia al Sprint 2.4, y retirar la nota ya superada de la 1.4.2 en `docs/roadmap.md`.

---

### H37 · Baja · Preexistente con superficie ligeramente ampliada · Puede ir a una tarea posterior (Sprint 2.3 junto a R33)
**Los ingredientes añadidos sin red a una receta borrada después pueden seguir apareciendo como sugerencias en la lista de la compra**

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:54-60` (`RecipeIngredientDao.observeAllIngredients`, preexistente)
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:792-800` (`familyIngredients` → `shoppingCatalog`)
- **Escenario concreto:**
  1. Al desacoplar los ingredientes de su receta y no liquidar en Room las filas `syncVersion = 0L` cuando la receta se marca borrada (residuo ya conocido como R33 en Sprint 2.3), un ingrediente añadido sin red a una receta que luego borra otra persona (o se borra aquí) nunca recibe borrado desde el servidor y permanece en `recipe_ingredients` con `deleted = 0`.
  2. `findPending` y `observePending` filtran `r.deleted = 0` (por lo que no bloquea ni despierta la sincronización), y el aislamiento entre familias se mantiene (`r.familyId = :familyId`). Sin embargo, `observeAllIngredients` no exige `AND r.deleted = 0`, así que ese ingrediente (y los de cualquier receta borrada online antes del siguiente pull) sigue alimentando `ShoppingSuggestions.catalog`.
- **Propuesta mínima:** Añadir `AND r.deleted = 0` a `RecipeIngredientDao.observeAllIngredients` (y liquidar el contenido local al confirmar/descargar el borrado de una receta al abordar R33 en el Sprint 2.3).

---

## Valoración del resto de puntos del ámbito (ronda 2)

1. **Comprobación de las correcciones de ronda 2 (R28, R29, R30, R34 y `serverWinsWithoutBase`):**
   - **R28 (`RecipeOwner`):** bien resuelto. `RecipeFormScreen.kt:85` captura `(familyId, userId, cacheGeneration)` al abrir el alta y `RecipeRepository.create` (`Repositories.kt:563-568`) revalida dentro de la transacción de Room (serializada con `clearAllTables()`), evitando que una receta nueva caiga en otra familia o sobreviva a un cambio de sesión/caché. El mensaje es comprensible y no cierra el formulario para no perder el texto escrito.
   - **R29 (borrados sin contenido):** `Repositories.kt:1001-1012` omite `name`, `quantity`, `unit`, `note`, `instruction` y `timerMinutes` cuando `deleted = true`, compatible con las anotaciones de `SyncIngredientPushItem.java`, `SyncStepPushItem.java` y las ramas `deleted` de `SyncService.java:545-551,591-597`. Desbloquea la eliminación de filas heredadas no válidas de la 1.5.0.
   - **R30 (`editedContent` y orden concurrente):** la nueva implementación (`Repositories.kt:276-310`) es limpia y no sorprende a la familia:
     - sin mover filas, respeta el orden que haya puesto otra persona en `live`;
     - cada fila añadida se ancla delante de la siguiente fila viva que tenía detrás en el formulario (preservando también el orden entre varias filas nuevas consecutivas), o al final si no había ninguna detrás;
     - si no se añadió, quitó ni movió nada (`sameRows`), no renumera ni vuelve a subir filas no tocadas aunque haya huecos en `position`;
     - si la persona movió filas explícitamente, prevalece su orden y lo añadido entretanto por otra persona queda al final sin perderse;
     - toda fila nueva (que nace con `position = 0` en `saveContent`) fuerza `rows.size != kept.size` → `sameRows = false`, garantizando siempre `position >= 1` (`@Min(1)` en servidor).
   - **R34 y `SyncRepositoryRoomTest`:** `FakeRecipeServer` (`RecipeSaveTest.kt:598-627`) valida límites incluso en borrados y aplica borrado en cascada de ingredientes y pasos. La corrección de los fixtures de `SyncRepositoryRoomTest.kt:537,627-628` (de versión `0L` a `1L`/`2L`) es coherente con la migración `V22` ya desplegada en producción, donde el servidor nunca entrega filas en versión 0.
   - **`serverWinsWithoutBase` (`Repositories.kt:196`):** cambiar `>` a `>=` para filas `UNRESOLVED_SYNC_VERSION` evita subir como modificación propia una copia de la 1.4.1 que ya había sido editada en el servidor antes de copiarse, manteniendo la prioridad local cuando el cambio de aquí es posterior (`UpgradeSyncTest.kt:89-119`).
2. **Privacidad entre familias y dispositivos compartidos:** sin regresiones ni fugas. `create` exige coincidencia exacta de `RecipeOwner` dentro de la transacción; `update` exige `recipe.familyId == familyId` y `findByIdForFamily`; `findPending` y `PendingSyncDao.observePending` filtran siempre por `familyId` y `r.deleted = 0`; `forgetUnsentDeletes` actúa solo sobre los IDs enviados sin ACK y acotados a `deleted = 1 AND syncVersion = 0`.
3. **Proporcionalidad de la solución:** muy bien equilibrada. Retirar el acoplamiento de ingredientes y pasos a `r.syncVersion <= 0` y eliminar `editedRecipeIds` ha simplificado `SyncRepository` y lo ha alineado con el patrón de la compra, con cambios acotados y cobertura amplia (315 pruebas, incluidas pruebas de render Compose y verificación por mutación declarada).
4. **Fidelidad documental (`HANDOFF.md`, `CONTINUAR.md`, `docs/roadmap.md`):** `HANDOFF.md` y el plan vigente de `docs/roadmap.md` reflejan fielmente el código, los residuos y las autorizaciones vigentes; solo quedan los dos flecos Bajas de **H36**.

---

## Validación ejecutada y no ejecutada

- **Ejecutado en esta revisión (solo lectura, sin ejecutar comandos, modificar archivos ni lanzar subagentes):**
  - Lectura íntegra de `encargo-antigravity.md`, `informe-anterior-antigravity.md`, `diff-ronda.patch`, `diff-tarea.patch` (parte de producción), `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json` y los archivos completos en `fuentes/` (`Daos.kt`, `Entities.kt`, `RecipeInput.kt`, `Repositories.kt`, `RecetasViewModel.kt`, `RecipeFormScreen.kt`, `RecipeScreens.kt`, `RecetasApi.kt`, `ApiDtos.kt`, `SyncWorker.kt`, `SyncService.java`, `RecipeService.java`, `SyncPushRequest.java`, `SyncRecipePushItem.java`, `SyncIngredientPushItem.java`, `SyncStepPushItem.java`, `RecipeSaveTest.kt`, `RecipeFormRenderTest.kt`, `RecetasViewModelTest.kt`, `RecipeRepositoryOfflineTest.kt`, `UpgradeSyncTest.kt`, `ConcurrentEditSyncTest.kt`, `SyncRepositoryRoomTest.kt`, `HANDOFF.md`, `CONTINUAR.md` y `roadmap.md`).
  - Verificación aritmética de `tests.txt`: 315 pruebas unitarias de Android (32 clases de prueba), 0 omitidas, 0 fallos, 0 errores; `evidencia.json` vinculada a `b47bf537556272f3a74b0d14b9de33924820729d` (`exit_code: 0`, 127 894 ms) con `owned_paths` actualizado; `scan.txt` con 0 hallazgos en Semgrep y 0 secretos verificados en TruffleHog (3 falsos positivos conocidos `example.test`).
- **No ejecutado:**
  - En esta revisión en solo lectura no se han compilado módulos, ni ejecutado pruebas ni mutaciones, ni levantado el emulador ni el escaneo de seguridad.
  - Según lo declarado en el encargo y `HANDOFF.md`, tampoco se han probado en el ciclo de implementación: dispositivo real, compilación `release`, cambio de familia real con el formulario abierto, reordenado táctil en pantalla ni dos móviles editando a la vez.

---

**Revisiones pendientes:** ronda 2 de Codex sobre `fix-2026-12-22-recetas-guardado` (ámbito: persistencia, sincronización, límites del servidor y pruebas).

**Cierre:** ronda 2 favorable (`APROBADA_CON_RESERVAS`, cero bloqueantes). Queda despejado este ámbito a la espera del veredicto de Codex y con el Sprint 2.4 como compuerta obligatoria en el servidor antes de publicar la siguiente versión de Android.
