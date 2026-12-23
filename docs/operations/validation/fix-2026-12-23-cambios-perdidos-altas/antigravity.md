Commit: 02c28a5d68498ec4418a0dc8a0c0b8c451cd26ab
Evidencia-SHA256: 65f17a5d9fa0e858a00a35a6ea21795e957a6ed1a7b03f5077e0b37211bc4f3f
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión de diseño y riesgo (ronda 1 de 3) de `fix-2026-12-23-cambios-perdidos-altas` (`aea0fb2a..02c28a5d`, corrección desde `7a5b848c`, solo Android, Room 4 → 5). Revisión en modo solo lectura sobre los archivos preparados en `.superpowers/revision-24/`, sin modificar archivos, sin ejecutar comandos y sin lanzar subagentes.

**Impiden aprobar H80 (Alta) y H81 (Media).** El cambio resuelve correctamente R71, R72 (en `unmarkedAfterwards`), R73, R74, H71 y H72, y resuelve R70 en recetas, ingredientes, pasos, despensa y notas; pero deja dos lagunas reales en la corrección de R70: el borrado de un favorito recién creado sin respuesta puede borrar un favorito posterior de otra persona (**H80**), y un alta de lista o producto de la compra cuya respuesta se perdió y no volvió a tocarse sube una escritura redundante a `v2` que descarta tachados o ediciones sin red de otra persona (**H81**).

---

## Estado de los hallazgos de la ronda anterior

| ID | Severidad anterior | Estado en `02c28a5` | Comprobación en código y pruebas |
|---|---|---|---|
| **R70** | Alta | **Parcialmente resuelto** | `pushBaseVersionOrNew` (`Repositories.kt:155, 1068-1133`) envía `baseSyncVersion = 0L` en altas de recetas, ingredientes, pasos, despensa, notas y compra, y `mergePulled` (`:230`) solo conserva un `syncVersion == 0L` sobre `remote.syncVersion == 1L`. Cubierto en `ConcurrentEditSyncTest.kt:505-588`, `RecipeSaveTest.kt:188-203` y emulador API 33. Quedan abiertos **H80** (borrado de favorito creado aquí sin versión base y excepción `local is FavoriteRecipeEntity` en `mergePulled`) y **H81** (alta intacta de compra sin `serverWins` que avanza innecesariamente el servidor a `v2`). |
| **R71** | Alta | **Resuelto** | `FamilyNoteDao.detachFromDeletedRecipes` (`Daos.kt:325-330`) exige `deleted = 1 AND syncVersion > 0` (solo borrados confirmados por el servidor). `readPendingBatch` (`Repositories.kt:1038-1056`) solo separa la nota en la copia del lote saliente cuando el borrado de la receta está pendiente, y `applyAcks` (`:1319`) consolida la desvinculación en Room al confirmarse el borrado. Cubierto ante `409`, confirmación y respuesta perdida (`ConcurrentEditSyncTest.kt:443-501`). Detalle menor en **H83**. |
| **R72** | Alta | **Resuelto en `unmarkedAfterwards`** | `unmarkedAfterwards` (`Repositories.kt:901-913`) agrupa todas las retiradas locales pendientes de la receta y, si alguna tiene versión esperada en `sent_changes`, ignora las fechas para todas. Cubierto con marca anterior sin subir y reloj adelantado (`ConcurrentEditSyncTest.kt:1048-1056`). Véase **H80** para la variante con el mismo identificador de favorito. |
| **R73** | Media | **Resuelto** | `edited(shown, typed, current)` (`Repositories.kt:139`) se aplica en `StockRepository.update` (`:712-723`), `FamilyNoteRepository.update` (`:1592-1601`) y `ShoppingListRepository.updateItem` (`:1489-1495`), omitiendo la escritura si `changed == current`. Cubierto en `ConcurrentEditSyncTest.kt:644-714`. Matiz menor en `renameList` (**H82**). |
| **R74** | Baja | **Resuelto** | `contentDigest()` (`Repositories.kt:182`) usa `field.trim { it <= ' ' }.ifEmpty { null }`, alineado con `String.trim()` de Java para `U+00A0` (`ConcurrentEditSyncTest.kt:717-729`). Detalle residual menor en **H83**. |
| **H70** | Baja | **Bien aplazado** (fuera de `owned_paths`) | `docs/roadmap.md:17, 19, 22` sigue con el mismo desfase porque no pertenece a `owned_paths` de esta tarea; se mantiene anotado en **H82** para actualizarlo al cerrar el sprint 2.2 o al abrir el 2.3/3.2. |
| **H71** | Baja | **Resuelto** | `StockRepository` y `FamilyNoteRepository` guardan textos recortados y opcionales vacíos como `null` (`Repositories.kt:141, 696-697, 713-718, 1580-1581, 1593-1595`; `ConcurrentEditSyncTest.kt:690-704`), y se retira `CreateNoteRequestDto` de `ApiDtos.kt`. |
| **H72** | Baja | **Resuelto** | Ambas partes quedan resueltas junto a R73 (fusión campo a campo en formularios) y R71 (no desvincular la nota hasta confirmar el borrado de la receta). |
| **R66** | Baja | **Bien aplazado** | Sigue sin medición que justifique añadir índices o complicar el esquema para el volumen de una app familiar; queda declarado en `HANDOFF.md:39`. |

---

## Hallazgos nuevos

### H80 — Alta — Quitar un favorito recién creado sin respuesta puede borrar el favorito posterior de otra persona

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:151-155, 229-231, 1136-1140`
  - `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/ConcurrentEditSyncTest.kt:1098-1111`
  - Contraste servidor (sin cambios en esta tarea): `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:899-915`
- **Origen:** Parcialmente anterior y **consolidado en `02c28a5`**. El envío de `pendingFavoriteDel` con `baseSyncVersion = null` era anterior; la excepción explícita `local is FavoriteRecipeEntity` en `mergePulled` (`Repositories.kt:230`), el comentario que excluye los favoritos de R70 porque «marcar dos veces es lo mismo» (`:153`) y la prueba que fija la sobrescritura sobre `favoriteDto(3L)` (`ConcurrentEditSyncTest.kt:1098-1111`) se introducen en `02c28a5`.
- **Escenario concreto:**
  1. Una receta `r-1` nunca ha sido favorita. Persona A la marca: Room crea `f-1` con `syncVersion = 0L, deleted = false`.
  2. La subida de A llega al servidor, que guarda `f-1` en `v1` (`deleted = false`), pero la respuesta se pierde.
  3. Sin haber sincronizado, A quita el favorito: Room deja `f-1` con `syncVersion = 0L, deleted = true`. A queda sin red.
  4. Entretanto, Persona B descarga `f-1 (v1)`, quita el favorito (`v2, deleted = true`) y más tarde B (o C) vuelve a marcar la receta: el servidor restaura `f-1` en **`v3`** (`deleted = false`).
  5. A recupera red y llama a `pushThenPull()`:
     - **En subida directa:** `pendingFavoriteDel` (`Repositories.kt:1138`) envía `f-1` con `baseSyncVersion = null, deleted = true`. En `SyncService.java:901, 911`, `baseSyncVersion == null` omite `requireNoConflict`, y el servidor borra `f-1` a `v4` sin `409`, eliminando el favorito `v3` de B/C.
     - **Tras una descarga previa o un `409` en otra fila del lote:** aunque llegue `f-1 (v3, deleted = false)` antes del borrado, `mergePulled` (`Repositories.kt:230`) evalúa `local is FavoriteRecipeEntity` como verdadero y reasienta `f-1 (v0, deleted = true)` a `-3L`, de modo que el reintento envía `baseSyncVersion = 3L, deleted = true` y borra igualmente el favorito `v3` de B/C.
  - Si la receta ya había tenido un favorito antiguo con otro identificador, R72 (`unmarkedAfterwards`) sí evita borrar el favorito posterior de otra persona; en el caso más común (receta nunca marcada antes, donde el servidor conserva el identificador `f-1` de A), la protección falla por completo. El argumento «marcar dos veces es lo mismo» solo vale para `deleted = false`, no para `pendingFavoriteDel`.
- **Propuesta mínima:**
  - Usar `pushBaseVersionOrNew(it.syncVersion)` en `pendingFavoriteDel` (y también en `pendingFavorites`: si `f-1` no existe en el servidor —incluso existiendo otro favorito antiguo de la misma receta— `existing` está vacío y no hay `409`; si `f-1` sí existe por respuesta perdida, el `409` lo resuelve en `v1`/`v2` sin reescritura innecesaria).
  - Retirar `local is FavoriteRecipeEntity` de `Repositories.kt:230` para que un favorito local con `syncVersion == 0L` y mismo identificador solo se reasiente sobre `remote.syncVersion == 1L` (única versión posible de su propia alta en el servidor).
  - Corregir `ConcurrentEditSyncTest.kt:1098-1111` a `favoriteDto(1L)` (alta propia sin respuesta) y añadir el caso con `favoriteDto(3L)` (otra persona lo quitó y lo volvió a marcar) comprobando que gana el servidor.
- **Impide aprobar.**

### H81 — Media — Un alta de la compra sin respuesta que no volvió a tocarse sube una escritura innecesaria a `v2` y puede descartar cambios sin red de otra persona

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:228-231, 945-964`
- **Origen:** Parcialmente anterior (antes de `02c28a5`, el reenvío con `base = null` ya avanzaba el servidor de `v1` a `v2`), pero **asimetría dejada abierta en la corrección de R70 en `02c28a5`**: para recetas, ingredientes, pasos, despensa y notas, `applyPullPage` (`:860`) pasa `::serverWinsWithoutBase` a `mergePulled`, de modo que un alta no tocada cuya respuesta se perdió se liquida directamente en `v1` sin reenvío; en cambio, `applyPulledShopping` (`:948-950, 958-960`) omite `serverWins`.
- **Escenario concreto:**
  1. Persona A crea en casa una lista de la compra o añade el producto «Leche» (`syncVersion = 0L`, `checked = false`). La subida llega al servidor (`v1`), pero la respuesta se pierde. A no vuelve a tocar el producto.
  2. Persona B descarga la lista (`v1`) y entra al supermercado sin cobertura, donde tacha «Leche» (`checked = true, syncVersion = -1L`) o edita su cantidad.
  3. Antes de que B vuelva a tener señal, el móvil de A sincroniza (`pushThenPull()`): envía «Leche» con `baseSyncVersion = 0L`, recibe `409` y `recoverFromConflict` descarga «Leche» en `v1`.
  4. Como `applyPulledShopping` no pasa `serverWins`, `mergePulled` (`:230`) entra en la segunda rama (`remote.syncVersion == 1L`) y reasienta la fila intacta a `-1L`. El reintento inmediato del mismo `pushThenPullLocked` vuelve a enviar exactamente «Leche» (`checked = false, baseSyncVersion = 1L`), avanzando el servidor a **`v2`** sin ningún cambio real.
  5. B sale del supermercado y sincroniza su tachado (`baseSyncVersion = 1L`): el servidor responde `409` frente a `v2` y **el tachado o la edición de B se descartan**, aunque A nunca volvió a modificar el producto.
- **Propuesta mínima:**
  - En `mergePulled` (`Repositories.kt:229`), dar por aplicada `remote` también cuando el alta local está activa, coincide con `v1` y tiene el mismo contenido que ya guardó el servidor: `base == null && (remote.deleted || serverWins(local, remote) || (local.syncVersion == 0L && !local.deleted && remote.syncVersion == 1L && local.contentDigest() == remote.contentDigest())) -> remote`. Esto evita el avance innecesario a `v2` en listas y productos de la compra (y también en otras entidades si se editó y se devolvió al valor inicial) sin romper las pruebas existentes de `SyncRepositoryTest.kt:671` (donde el nombre local difiere del remoto) ni `:837` (copia `LEGACY`).
  - Añadir una prueba con dos clientes o estado de servidor para un producto de la compra creado con respuesta perdida y no editado después: tras `pushThenPull()`, la versión del servidor sigue en `1L` y una edición posterior de otra persona con `baseSyncVersion = 1L` se aplica sin `409`.
- **Impide aprobar** (corregible junto a H80 en el mismo bloque de `mergePulled`).

### H82 — Baja — Imprecisiones en `HANDOFF.md`, `renameList` sin omitir guardados idénticos y desfase aún abierto en `docs/roadmap.md`

- **Ubicación:**
  - `HANDOFF.md:24, 27, 36`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1420-1429`
  - `docs/roadmap.md:17, 19, 22` (fuera de `owned_paths`, seguimiento de **H70**)
- **Origen:** Introducido en `02c28a5` en el caso de `HANDOFF.md`; anterior en `renameList` y heredado en `docs/roadmap.md` (H70).
- **Escenario concreto:**
  1. `HANDOFF.md:24` justifica dejar los favoritos sin versión base porque «marcar dos veces es lo mismo», omitiendo los borrados (`pendingFavoriteDel`, **H80**).
  2. `HANDOFF.md:27` indica que al guardar compra sin cambios no se sube nada y se conserva lo actual; se cumple en `ShoppingListRepository.updateItem` (`Repositories.kt:1489-1495`), pero `ShoppingListRepository.renameList` (`:1420-1429`) no comprueba `cleanName == list.name`: pulsar «Guardar» sin cambiar el nombre en `ShoppingListNameDialog` deja la lista pendiente y puede pisar un renombrado concurrente.
  3. `HANDOFF.md:36` declara como residuo específico de la 1.5.0: «Algo creado en la 1.5.0 cuya respuesta se perdió y que se vuelve a tocar antes de actualizar: si otra persona también lo cambió, gana el servidor». Que gane el servidor cuando otra persona lo cambió ocurre igualmente con lo creado en esta versión; el residuo específico de actualizar desde la 1.5.0 es una **edición** (o un segundo envío de un alta que ya dejó `v2`) cuya respuesta se perdió *antes* de actualizar a Room 5: al no existir `sent_changes` en la 1.5.0, un cambio local posterior pierde contra la versión de esa subida aunque nadie más la tocara.
  4. `docs/roadmap.md:17, 19, 22` mantiene el desfase recogido en **H70** («que solo sube recetas así» en 2.4 y «el de recetas ya lo hace desde el 2.1» en 3.2).
- **Propuesta mínima:** Ajustar los tres puntos de `HANDOFF.md` al corregir H80/H81, añadir `if (cleanName != list.name && cleanName != current.name)` en `renameList` si se toca `Repositories.kt`, y actualizar `docs/roadmap.md` al cerrar el sprint 2.2 o al abrir el 2.3/3.2.
- **Puede ir a una tarea posterior** (conviene aprovechar la ronda 2 para `HANDOFF.md` y `renameList`).

### H83 — Baja — Dos bordes menores en R71 (`applyPullPage`) y R74 (`trim()` de Kotlin en formularios)

- **Ubicación:**
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:141, 182, 696, 713, 874-891, 1580, 1593`
  - `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/StockScreens.kt:421`; `NotesScreens.kt:322`
  - Contraste servidor: `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:1230-1241`
- **Origen:** Introducido en `02c28a5`.
- **Escenario concreto:**
  1. `applyPullPage` (`Repositories.kt:874-891`), a diferencia de `applyAcks` (`:1319`), no ejecuta `detachFromDeletedRecipes(familyId)` tras confirmar el borrado de una receta. Si se pierde la respuesta de un lote que borró una receta y editó su nota asociada, y la nota no se vuelve a tocar, `recoverFromConflict` compara la huella local (aún con `recipeId`) frente a la remota (con `recipeId = null`), la reasienta a `-4L` y hace una subida redundante idéntica a `v5` (como se observa en `ConcurrentEditSyncTest.kt:491`). Además, si otra persona borró la receta, la nota pendiente conserva `recipeTitle` en pantalla hasta la siguiente preparación de lote.
  2. `contentDigest()` usa `trim { it <= ' ' }.ifEmpty { null }` (no convierte a `null` una cadena formada solo por espacios Unicode como `U+3000`, que Java `isBlank()` sí trata como vacía en `trimToNull`), mientras que `StockScreens`, `NotesScreens`, `cleaned()` y los repositorios usan Kotlin `.trim()` (que elimina `U+00A0`, a diferencia del servidor): si otro cliente (p. ej. escritorio) guardó un texto acabado en `U+00A0`, abrir el formulario en Android y guardar sin editarlo lo marcará como cambiado.
- **Propuesta mínima:** No requiere cambios para aprobar; si se desea afinar después, llamar a `detachFromDeletedRecipes(familyId)` en `applyPullPage` tras confirmar recetas borradas (antes de mezclar notas) y homogeneizar `trim` con el servidor.
- **Puede ir a una tarea posterior.**

---

## Valoración de diseño, riesgos y documentación

- **Qué ve y qué conserva cada persona (con red, sin red, respuesta perdida y cambios simultáneos):**
  - *Recetas, despensa y notas:* El flujo único offline-first + `baseSyncVersion = 0L` en altas cierra bien R70: un alta cuya respuesta se perdió ya no pisa un cambio posterior de otra persona (`409` → gana el servidor), y si nadie más la tocó, las ediciones o borrados locales posteriores se conservan sobre `v1` y suben limpiamente. Guardar despensa, notas o productos de la compra desde un formulario abierto mientras llega un cambio remoto conserva los campos ajenos no tocados y no encola nada si no hubo cambios reales.
  - *Notas con receta borrada:* R71 evita desvincular notas en Room si el borrado local de la receta es rechazado (`409` o `403`), y solo consolida la desvinculación cuando el servidor confirma el borrado.
  - *Favoritos y compra:* Persisten los dos puntos de pérdida de cambios ajenos recogidos en **H80** (borrado de favorito creado aquí tras respuesta perdida cuando otra persona lo desmarcó y volvió a marcar) y **H81** (alta de compra intacta tras respuesta perdida que avanza a `v2` y hace chocar un cambio sin red posterior de otra persona). En el resto de secuencias de favoritos (incluidos múltiples intentos con reloj adelantado en `unmarkedAfterwards`), no reaparecen favoritos quitados ni se pierden remarcados ajenos.
  - *Permisos (`MEMBER`):* Los mensajes claros (`FORBIDDEN_*`) y el avance de descarga ante `403` siguen intactos; no hay regresiones de visibilidad entre familias.
- **Actualización desde la 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - `MIGRATION_4_5` (`AppContainer.kt:102, 129-133`) sigue siendo estrictamente aditiva y coincide con `Entities.kt:155-156`, `RecetasDatabase.kt:18-20` y `5.json:761-805`. Conserva lo pendiente de la 1.5.0 (y encadena `3 → 4 → 5` desde la 1.4.1, verificado en `UpgradeSyncTest.kt:135, 199-212`).
  - Vuelta atrás: antes de publicar una versión con Room 5 basta revertir en Git; una vez publicada, volver atrás exige una versión posterior manteniendo Room ≥ 5 (`HANDOFF.md:40`).
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - `sent_changes` solo almacena `(id, resultVersion, sha256, familyId)`, sin texto claro adicional, y tanto `findAll` como `forgetSettled` filtran por `familyId` (`Daos.kt:399-415`), sin cruce entre familias.
  - Al formar parte de `RecetasDatabase` (`RecetasDatabase.kt:18`), `database.clearAllTables()` la vacía al cerrar sesión, borrar cuenta, cambiar de servidor con sesión abierta o entrar con otro usuario/servidor (protegido por `pendingWipe` e `invalidateCache()`, y por `isCurrent`/`acceptsAcks` dentro de transacción en `rememberSent` y `forget`). Sigue pendiente el tratamiento general de pendientes al salir/cambiar de sesión en el sprint 6.2.
- **Proporcionalidad:**
  - La solución es proporcionada: reutiliza `requireNoConflict` del servidor con `baseSyncVersion = 0L` sin tocar el backend ni el contrato, mantiene la tabla auxiliar mínima `sent_changes` y evita sobrescrituras desde formularios con una única función auxiliar `edited`. Corregir **H80** y **H81** simplifica aún más `mergePulled` y `pushRequestFor` al eliminar excepciones asimétricas.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - Reflejan en lo esencial lo implementado y las cifras reales (`372` pruebas, `0` fallos, pruebas en emulador API 33 y residuos generales), salvo las imprecisiones concretas señaladas en **H82** (y **H70** en `docs/roadmap.md`).

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impiden aprobar (2 hallazgos):**
  - **H80 (Alta):** borrado de un favorito creado sin respuesta que puede eliminar un favorito posterior (`v3`) de otra persona (`Repositories.kt:230, 1138` y `ConcurrentEditSyncTest.kt:1098-1111`).
  - **H81 (Media):** alta intacta de lista o producto de la compra tras respuesta perdida que se reenvía a `v2` y puede descartar cambios sin red de otra persona (`Repositories.kt:229, 948, 958`).
- **Pueden ir a una tarea posterior:**
  - **H82 (Baja):** precisiones de `HANDOFF.md` (conviene actualizarlas en la ronda 2), `ShoppingListRepository.renameList` sin cambios y actualización de `docs/roadmap.md` (**H70**, fuera de `owned_paths`).
  - **H83 (Baja):** `detachFromDeletedRecipes` en `applyPullPage` tras borrado confirmado de receta y armonización de espacios Unicode no corrientes entre formularios/huella y servidor.
  - Residuos ya declarados fuera de ámbito: coste con mucho pendiente (**R55**/**R66**), avisos de conflicto y R31/R33 (sprint 2.3), cierre/cambio de sesión con pendientes (sprint 6.2) e iOS (excluido por decisión del usuario).

---

## Validación

- **Ejecutada (inspección en solo lectura sobre `.superpowers/revision-24/`, sin ejecutar comandos):**
  - Revisión completa de `diff-correccion.patch` (848 líneas), las partes de producción y esquema de `diff-tarea.patch` (`5.json`, `AppContainer.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `RecetasApi.kt`, `ApiDtos.kt`, `Repositories.kt`, `NotesScreens.kt`, `RecetasViewModel.kt`, `StockScreens.kt`), `log.txt`, informes de la ronda anterior (`anterior-codex.md`, `anterior-antigravity.md`), `evidencia.json` (`02c28a5d68498ec4418a0dc8a0c0b8c451cd26ab`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, 106.238 ms, 21 rutas en `owned_paths`, `supersedes: ["fix-2026-12-23-cambios-perdidos-sync"]`), `tests.txt` (suma independiente confirmada: 372 pruebas en 34 clases, 0 omitidas/fallos/errores), `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes) y las fuentes aportadas (`Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `StockScreens.kt`, `NotesScreens.kt`, `ShoppingEditors.kt`, `SyncService.java`, `HANDOFF.md`, `roadmap.md` y suites de pruebas relevantes).
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilaciones, pruebas de mutación, herramientas de escaneo ni `owasp-compliance-checker`, ni ha recalculado localmente el SHA-256 de `evidencia.json` (se usa el proporcionado en el encargo y contrastado con el ledger en modo lectura).
  - No se han inspeccionado las clases de entidad Java del servidor (fuera de `fuentes/`; el valor inicial `syncVersion = 1L` tras el primer alta se apoya en `SyncService.java`, la prueba real en emulador declarada en `HANDOFF.md` y la revisión previa del servidor por Codex).
  - Según lo declarado en `HANDOFF.md`: no probado en móvil real, compilación release ni actualización sobre una instalación real de la 1.5.0.
  - iOS excluido por decisión expresa del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

R71, R72 (en `unmarkedAfterwards`), R73, R74, H71 y H72 están resueltos, y R70 lo está para recetas, despensa y notas; quedan dos correcciones acotadas que impiden aprobar (**H80** Alta en borrado de favorito recién creado y **H81** Media en alta intacta de compra tras respuesta perdida), ambas corregibles en `mergePulled` y `pushRequestFor` con cambios mínimos.
