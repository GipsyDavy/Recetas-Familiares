Commit: 979a5e8141a038696d9e409258635a9ded94c7c2
Evidencia-SHA256: 4bdd9d10ce24b77379ec383d677f27df2d8fa4eb48927a2d4d31b3398fd19992
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: Gemini 4 Neon, esfuerzo xhigh]

Modelo y esfuerzo efectivos confirmados en la sesión: Gemini 4 Neon con esfuerzo `xhigh` (cumple `gemini-4-neon xhigh` del encargo y `docs/operations/modelos-multiagente.md` para revisión H de sincronización).

## Estado de los hallazgos anteriores (`informe-anterior.md`, sobre `5193356`)

1. **[Media — RESUELTO]** (H23) `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1304-1339` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:265-284` — Eliminado `findDeletedByRecipeId`: Android ya nunca reutiliza una fila de favorito borrada, de modo que un `discardedFavorite` (`deleted = true, syncVersion = 1L`) queda inerte en Room y no puede entrar en un bucle de borrados pendientes.
2. **[Media — RESUELTO]** (H19) `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1066-1081,1327-1334` — Marcar sin red crea siempre una fila nueva en versión `0L` (que el servidor une a la existente) y `unmarkedRecipes` solo excluye los `createdFavoriteIds` (altas enviadas), no los borrados. Volver a marcar sin red mientras se sube el borrado ya no se pierde con el ACK del borrado ni reintroduce el favorito si se vuelve a quitar durante la subida.
3. **[Baja — ABIERTA, diferida, anterior a esta corrección]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingEditors.kt:144-169` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:91-92` — Error de validación en `SnackbarHost` detrás del diálogo modal y mensaje `INVALID_SHOPPING_ITEM` sin indicar topes.
4. **[Baja — ABIERTA, diferida, anterior a esta corrección]** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:63` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:131,208,658,683` — La ayuda F1 sigue diciendo *«cualquiera puede añadir y marcar»* frente a la restricción `OWNER`/`ADMIN`, y algunos errores muestran `ex.getMessage()` crudo.
5. **[Baja — ABIERTA, diferida, anterior a esta corrección]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:871-891` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:688-702` — «Compartir» en Android y «Exportar» en escritorio omiten `note` y formato homogéneo de cantidad/unidad.

## Evaluación del diseño, concurrencia, despliegue y residuos

### 1. Proporcionalidad y corrección de H19–H24 (`5193356..979a5e8`)

- **Favoritos sin reutilización local (H19, H20, H23 — `Repositories.kt:1066-1081,1304-1339`, `Daos.kt:265-284`):** Diseño más simple y sólido que intentar reciclar el tombstone local. Crear siempre una fila nueva en `syncVersion = 0L` sin red y borrar todas las copias activas en `toggle` (`findAllByRecipeId`) elimina a la vez la pérdida durante el borrado en vuelo (H19), la subida con versión caducada tras quitar con red (H20) y la reutilización de un `discardedFavorite` fantasma (H23). Acotar la excepción de `reconcileAcks` a `createdFavoriteIds` cierra además el caso de quitar durante la subida un lote que llevaba a la vez el borrado del viejo y el alta del nuevo.
- **Favorito huérfano y aislamiento familiar (H21 — `Repositories.kt:572`, `SyncService.java:904-910,934-939`):** Correcto y sin fuga entre familias. Android olvida los favoritos al olvidar una receta nunca subida (`deleteByRecipeId` dentro de la transacción de `deleteRow`). En el servidor, si una familia sube un alta de favorito cuya receta no existe en esa familia (nunca subió o pertenece a otra), `discardedFavorite` no escribe nada en PostgreSQL y responde siempre con el `familyId` del emisor, `recipeTitle = null` y `deleted = true`, haciendo indistinguible una receta inexistente de una ajena (cero oráculo) y desbloqueando además la versión 1.4.1 publicada sin actualizar el APK.
- **Bloqueo de la receta al marcar favorito (H24 — `FavoriteRecipeService.java:61`, `SyncService.java:359`):** Proporcionado y libre de interbloqueos. `FavoriteRecipeService.createFavorite` bloquea `Recipe → Favorite`, en el mismo orden que `SyncService.lockPushedRows` (`Family → Recipes por id → Stock por id → Favorites por id → Notes por id`). `deleteFavorite` solo bloquea su fila de favorito y no adquiere un segundo bloqueo tras ella. Verificado en PostgreSQL real en los tres cruces (`push/rest`, `rest/push`, `rest/rest`) por `SyncControllerTest.markingTheSameRecipeAtTheSameTimeLeavesOneFavorite`.
- **Juicio sobre H22 (`RecipeEntity.markContentChanged` sin subir `syncVersion` — `RecipeEntity.java:234-240`):** **Solución proporcionada y aceptable.**
  - Resuelve de raíz la desincronización de versión tras guardar ingredientes, pasos o fotos por REST en todos los clientes sin añadir peticiones extra ni cambiar contratos REST, y alinea `RecipeEntity.markContentChanged()` con el patrón ya aplicado en `ShoppingListEntity.markItemsChanged()`.
  - Cada ingrediente, paso y foto conserva su propia `syncVersion` y su detección de 409 (`anOfflineEditStillConflictsWithIngredientsSomeoneElseReplaced`), y `updatedAt` sigue cambiando para que `sync/pull` entregue la receta y su portada actualizada.
  - **Consecuencia aceptable:** Borrar sin red una receta cuyos ingredientes, pasos o fotos cambió otra persona ahora borra la receta (y en cascada ese contenido bajo bloqueo de la receta) en lugar de devolver 409. Aunque rehacer ingredientes o subir fotos cuesta más trabajo que marcar un producto de la compra, el comportamiento coincide con el borrado con red (`DELETE /recipes/{id}` no exige versión) y con `ShoppingList`, es un borrado lógico (`deleted = true`, no destrucción física en PostgreSQL) y el borrado de una receta es una acción explícita; a cambio se evita el fallo determinista de H22 y se permite conservar a la vez una edición de metadatos de receta y un cambio de contenido.
- **Juicio sobre `FavoriteSyncSequencesTest.kt` (1536 secuencias):** Muy buena aportación como prueba basada en estados contra Room real; detecta 93 secuencias fallidas en el código anterior y excluye con precisión (108 secuencias) el residuo declarado de alta con respuesta perdida seguida de borrado antes de sincronizar. Sin embargo, su servidor simulado tiene una discrepancia menor de fidelidad en `Server.mark()` (`FavoriteSyncSequencesTest.kt:226`), que incrementa `version` incluso si el favorito ya estaba activo en el servidor, enmascarando una carrera muy estrecha descrita en el Hallazgo 1.

### 2. Coherencia entre plataformas, documentación y despliegue

- **Documentación vs código:** `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md:197-205`, `HANDOFF.md` y `CONTINUAR.md:7375-7396` describen con fidelidad lo implementado. Dos matices menores:
  1. `SyncControllerTest.java:660` mantiene un comentario obsoleto de la ronda anterior (ver Hallazgo 2).
  2. `CONTINUAR.md:7383` afirma *«Editarla sin red ya no choca con ese cambio de contenido y se conservan los dos»*. El resultado final es cierto (se conservan ambos cambios), aunque si otra persona sustituyó ingredientes o pasos existentes y el móvil empuja antes de descargar, `readPendingBatch` (`Repositories.kt:871-872`) sigue incluyendo los ingredientes/pasos locales antiguos y la primera subida recibe un `409` en el hijo; `recoverFromConflict` actualiza el contenido conservando la edición de la receta (gracias a H22) y la siguiente sincronización la sube.
- **Orden de despliegue, migraciones `V21`/`V22` e instrucción del APK:** Correctos y coherentes. Fusionar en `main` despliega el backend y aplica `V21` (sube `updated_at` en compra) y `V22` (pasa `sync_version = 0` a `1` en el resto sin tocar `updated_at`). La instrucción de reparto del APK que pide abrir con red y esperar sincronización **solo** a quien haya marcado productos de la compra sin red con la versión anterior es exacta (`MIGRATION_3_4` marca la compra en `LEGACY_SYNC_VERSION` como copia limpia, mientras que el resto pasa por `UNRESOLVED_SYNC_VERSION` y descarga completa previa antes de subir nada).
- **Escritorio e iOS:** Escritorio no cambia en esta ronda y sigue coherente con el servidor (`updatedAt` en `markContentChanged` mantiene el pull incremental de recetas y portadas). iOS queda fuera de ámbito por decisión del usuario.

### 3. Juicio sobre los nueve residuos declarados en `CONTINUAR.md`

Los nueve residuos declarados siguen siendo **aceptables** para una app familiar:
1. **Menús sin bloqueo:** Aceptable; ningún cliente edita menús sin red.
2. **Alta creada en el teléfono cuya petición llegó con respuesta perdida y borrada antes de sincronizar puede reaparecer:** Aceptable; el borrado se puede repetir sin pérdida de datos ni fuga entre familias.
3. **Listado REST pedido antes de una subida y recibido después:** Aceptable; desfase visual transitorio hasta la siguiente sincronización, sin pisar el servidor.
4. **Subida de foto retiene su receta:** Aceptable; bloqueo acotado a una receta concreta mientras se guarda la foto para impedir carreras con su borrado.
5. **Versiones ya publicadas (1.4.1 y escritorio antiguo):** Aceptable como riesgo transitorio hasta repartir el APK inmediatamente después del despliegue; además, el servidor ya desbloquea a la 1.4.1 tanto en favoritos repetidos como en favoritos de recetas borradas o inexistentes.
6. **409 que descarta un cambio propio sin avisar:** Aceptable para cerrar esta tarea; solo afecta a la fila en conflicto y el aviso consta en tareas aparte.
7. **Favorito reenviado tras perder la respuesta y quitado por otro entretanto:** Aceptable; solo sucede cuando el reenvío cae en `sameRecipe` (otro identificador) y su efecto máximo es dejar el favorito marcado.
8. **Nota ligada a una receta borrada da 400:** Aceptable; Android no crea notas ligadas a recetas y queda documentado.
9. **ID de otra familia rechazado por PostgreSQL con 500:** Aceptable; la base de datos bloquea cualquier escritura ajena en las 10 tablas (protegido por `SyncControllerTest.pushingAnIdOfAnotherFamilyDoesNotTouchItsRow`).

## Hallazgos

### Introducidos o expuestos en esta corrección (`5193356..979a5e8`)

- **[Severidad: Baja]** `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/FavoriteSyncSequencesTest.kt:226,258-259`, `backend/src/main/java/org/gipsybuho/recetasfamiliares/favorites/FavoriteRecipeService.java:63-66` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:218-219` — **Discrepancia en el servidor simulado de `FavoriteSyncSequencesTest` que enmascara una carrera muy estrecha al volver a marcar con red un favorito cuyo borrado sin red ya está en vuelo.**
  - **Detalle:** En `FavoriteSyncSequencesTest.kt:226`, `Server.mark()` llama siempre a `write(...)` e incrementa `version` aunque la fila ya esté activa (`deleted == false`). En el backend real (`FavoriteRecipeService.java:63-66`), `createFavorite` llama a `favorite.restore()`. *(Nota de verificación: el archivo completo `FavoriteRecipeEntity.java` no estaba en `.superpowers/revision-6/fuentes/`, pero `diff-completo.patch` muestra que antes de `V22` `createFavorite` llamaba a `restore()` sobre filas nuevas y guardaba `sync_version = 0`, lo que confirma que `restore()` no incrementa `syncVersion` cuando `deleted == false`.)*
  - **Efecto si `restore()` es no-op sobre `!deleted`:** Partiendo de un favorito sincronizado `f-1 (v1, activo)`, si el usuario lo quita sin red (`f-1, -1, deleted=true`), empieza `pushThenPull` con ese borrado (`baseSyncVersion = 1`) y, en la ventana entre `readPendingBatch` y la llegada del push a PostgreSQL (`TOGGLE_ONLINE_BEFORE_THE_PUSH_ARRIVES`), el usuario vuelve a marcarlo **con red** (`POST /favorite-recipes` adelanta al push): el servidor devuelve `f-1 (v1, activo)` sin subir versión, Room guarda `f-1 (v1, activo)`, el push en vuelo pasa `requireNoConflict(1, 1)` y borra `f-1` a `v2`, y `reconcileAcks` (`base=1` no es `> 2`, `ack.deleted` gana) sobreescribe Room con `deleted=true`. No corrompe ni atasca la sincronización ni filtra datos; solo revierte un toque del corazón en una ventana de milisegundos. (De forma análoga, `Server.upsert` en la línea 258 sube `version` al reenviar un alta ya activa del mismo id, aunque eso no rompe la convergencia.)
  - **Propuesta mínima:** Verificar el cuerpo de `FavoriteRecipeEntity.restore()`. Si es no-op sobre `!deleted`, o bien incrementar `syncVersion` en `FavoriteRecipeService.createFavorite` cuando la fila ya existe activa (alineando el servidor real con `Server.mark()` y haciendo que el borrado obsoleto en vuelo reciba `409`), o bien ajustar `Server.mark()` a ese comportamiento real y documentar la ventana como residuo menor junto al resto.

- **[Severidad: Baja]** `backend/src/test/java/org/gipsybuho/recetasfamiliares/sync/SyncControllerTest.java:660` — **Comentario obsoleto tras H22.**
  - **Detalle:** El comentario de `theAckOfARecipeWithContentIsAValidBaseForTheNextChange` sigue diciendo `/** El contenido sube la versión de su receta: una respuesta anterior a él haría chocar el siguiente cambio propio. */`, contradiciendo `RecipeEntity.java:234-237`, `SyncService.java:327` y `SyncControllerTest.java:789`.
  - **Propuesta mínima:** Actualizar el comentario a que el contenido actualiza fecha y portada sin cambiar la versión de la receta, y que el ACK devuelve una base válida igual a la de la descarga.

### Anteriores a esta corrección (diferidos, sin cambios)

- **[Severidad: Baja]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingEditors.kt:144-169` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:91-92` — (Diferida) Error de validación en `SnackbarHost` detrás del diálogo modal y mensaje sin topes.
- **[Severidad: Baja]** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:63` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:131,208,658,683` — (Diferida) Texto de ayuda F1 desalineado con `OWNER`/`ADMIN` y `ex.getMessage()` crudo.
- **[Severidad: Baja]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:871-891` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:688-702` — (Diferida) «Compartir» y «Exportar» omiten `note` y formato homogéneo de cantidad/unidad.

## Validación ejecutada y no ejecutada

- **Ejecutada por Google Antigravity (solo lectura, sin ejecutar comandos, modificar archivos ni lanzar subagentes):**
  - Lectura íntegra de `.superpowers/revision-6/`: `encargo-antigravity.md`, `diff-ronda.patch` (941 líneas, `5193356..979a5e8`), `diff-correccion.patch` (3249 líneas), `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json` e `informe-anterior.md`, además de secciones relevantes de `diff-completo.patch` (migraciones `V21`/`V22`, entidades modificadas, `FavoriteRecipeEntity.prePersist`, `ShoppingListView`, `HelpContent`, `SyncControllerTest`).
  - Lectura de todas las fuentes en `.superpowers/revision-6/fuentes/`: `SyncService.java`, `RecipeEntity.java`, `RecipeRepository.java`, `RecipeContentService.java`, `RecipePhotoService.java`, `FavoriteRecipeService.java`, `ShoppingListService.java`, `Repositories.kt`, `Daos.kt`, `Entities.kt`, `FavoriteSyncSequencesTest.kt`, `ConcurrentEditSyncTest.kt`, `SyncControllerTest.java` (líneas 1–220 y 600–1000, además de la sección nueva completa), `especificacion.md`, `CONTINUAR.md` (líneas 7300–7412) y `HANDOFF.md`.
  - Contraste de gobernanza y estado en `docs/operations/modelos-multiagente.md`, `docs/operations/piloto-gobernanza.md`, `HANDOFF.md` y `.agents/review-ledger.yaml`. No se leyó ningún informe de otro agente sobre esta tarea.
- **Ejecutada por Claude Code (según `evidencia.json`, `tests.txt` y `scan.txt`; no ejecutada ni verificada por Google Antigravity):**
  - Evidencia sobre `979a5e8141a038696d9e409258635a9ded94c7c2` (`ran_at: 2026-12-22T12:53:46.378Z`):
    - `backend`: `mvn -B -f backend/pom.xml test` → `exit_code: 0` (`657273 ms`, 288 pruebas según `tests.txt`).
    - `desktop`: `mvn -B -f desktop/pom.xml test` → `exit_code: 0` (`6333 ms`, 174 pruebas y 1 omitida según `tests.txt`).
    - `android`: `gradle testDebugUnitTest --rerun-tasks` → `exit_code: 0` (`96168 ms`, 232 pruebas y `assembleDebug` correcto según `tests.txt`).
  - Rojo previo registrado en `tests.txt` para `SyncControllerTest` (H21, H22, H24), `ConcurrentEditSyncTest` (H19, H20, H21) y `FavoriteSyncSequencesTest` (93/1536 fallidas contra `8f7b445`; 0/1536 con la corrección, 108 excluidas por el residuo declarado).
  - Escaneo de seguridad (`scan.txt`, 2026-12-22 13:53:52): Semgrep 0 hallazgos (5 packs locales); TruffleHog 0 secretos verificados (3 falsos positivos conocidos `https://user:********@example.test`), salida 0.
- **No ejecutada por Google Antigravity:**
  - Ningún comando de terminal, compilación, suite de pruebas ni recálculo del SHA-256 de `evidencia.json` (solo contraste textual del hash entre `encargo-antigravity.md` y `.agents/review-ledger.yaml`).
  - Lectura del cuerpo completo de `FavoriteRecipeEntity.restore()` (archivo fuera de `.superpowers/revision-6/fuentes/`; inferido de `FavoriteRecipeService.java` y del diff de `FavoriteRecipeEntity.prePersist` en `diff-completo.patch`).
  - Escaneo propio con Semgrep o TruffleHog.
  - Pruebas manuales en emulador Android, escritorio JavaFX ni despliegue real de `V21`/`V22` en Hetzner (pendientes de orden del usuario).
  - iOS (fuera de ámbito por decisión del usuario).

## Revisiones pendientes y cierre

- **Revisiones pendientes:** `feat-2026-12-22-lista-compra-concurrencia` — ronda 3 de **Codex** (persistencia, concurrencia en servidor, sincronización y aislamiento).
- **Cierre:** Los seis hallazgos de la ronda anterior (H19–H24) quedan resueltos de forma proporcionada, sin hallazgos bloqueantes ni riesgos de aislamiento familiar; se aprueba con dos reservas Bajas de esta ronda y las tres Bajas diferidas previas. Integrar en `main` sigue requiriendo el veredicto favorable de Codex y la orden expresa del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
