Commit: 5193356de60ad736b48595827b4010eb1a5ac26a
Evidencia-SHA256: 6c799a329fbee865a3643cd44f1c60e2a0680f2bfb1d5e83eb4faa5d8a816dbb
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: Gemini 4 Neon, esfuerzo xhigh]

Modelo y esfuerzo efectivos confirmados en la sesión: Gemini 4 Neon con esfuerzo `xhigh` (cumple el encargo y `docs/operations/modelos-multiagente.md` para revisión H de sincronización).

## Estado de los hallazgos anteriores (`informe-anterior.md`, sobre `6e16e80`)

1. **[Baja — RESUELTO]** `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/SyncRepositoryRoomTest.kt:41,68,78,91,107` — Actualizados el comentario de clase y los nombres de prueba que aún hablaban de copias en versión 0 tras `V22`.
2. **[Matiz operativo de despliegue — ATENDIDO]** `HANDOFF.md:45-47` y `CONTINUAR.md:7327-7328` — La instrucción de reparto del APK pide sincronizar antes con la versión anterior **solo** a quien haya marcado productos de la compra sin red; el resto instala directamente tras desplegar el servidor.
3. **[Baja — ABIERTA, diferida, anterior a esta corrección]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingEditors.kt:144-169` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:91-92` — Error de validación de `ShoppingItemDialog` detrás del diálogo modal y mensaje `INVALID_SHOPPING_ITEM` sin indicar topes.
4. **[Baja — ABIERTA, diferida, anterior a esta corrección]** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:63` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:131,208,658,683` — La ayuda F1 sigue diciendo *«cualquiera puede añadir y marcar»* frente a la restricción `OWNER`/`ADMIN`, y algunos errores muestran `ex.getMessage()` crudo.
5. **[Baja — ABIERTA, diferida, anterior a esta corrección]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:871-891` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:688-702` — «Compartir» en Android y «Exportar» en escritorio omiten `note` (y en Android `unit` sin `quantity`; en escritorio `Double.toString()`).

## Evaluación del diseño, concurrencia, despliegue y residuos

### 1. Proporcionalidad y solidez de la corrección (`6e16e80..5193356`)

- **Bloqueo por familia en `sync/push` (H17 y H18 — `FamilyRepository.findLockedById`, `SyncService.java:268`):** Decisión **proporcionada y limpia** para una aplicación familiar. Serializar solo las subidas de una misma familia con `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`FOR NO KEY UPDATE` en PostgreSQL) resuelve de golpe tanto el reenvío de un alta cuya fila aún no es visible (H17) como los interbloqueos entre dos subidas con listas cruzadas (H18), sin afectar a otras familias y sin bloquear inserciones REST que solo referencian `families` por clave ajena (`FOR KEY SHARE`).
  - **Interacción push ↔ REST:** Las escrituras REST no bloquean la familia y bloquean como máximo una entidad raíz (`Recipe`, `StockItem`, `FavoriteRecipe`, `FamilyNote`, `ShoppingList`) antes de tocar sus hijos, en el mismo orden raíz → hijos que `SyncService`. Con los push en fila por familia, no hay ciclo de espera posible entre push y REST. `lockPushedRows` (`SyncService.java:351-376`) sigue siendo necesario frente a escrituras REST concurrentes y bloquea en orden determinista de `id`.
  - **Matiz técnico (no bloqueante):** El único caso donde REST y push (o dos REST) pueden chocar al crear a la vez no es por el UUID de clave primaria, sino por la restricción única `(family_id, recipe_id)` de `favorite_recipes` si aún no existe ninguna fila para esa receta (`FavoriteRecipeService.java:62`). En una familia es casi imposible y, si ocurriese un 500, el siguiente reintento converge sin pérdidas mediante `sameRecipe`.
- **ACK de receta al final del push (H14 — `SyncService.java:274-328`):** Sólido. `pushedRecipes` retiene las entidades gestionadas devueltas por `save()`, de modo que `toRecipeResponse` al final recoge la `syncVersion` definitiva tras ingredientes, pasos y fotos (y su portada actualizada). Evita conflictos 409 falsos en ediciones posteriores de la misma receta.
- **Relectura transaccional en Android y `reconcileAcks` (H10, H11, H12, H15):**
  - El diseño unificado (`deleteRow`, `readPendingBatch` en una única transacción, `saveUnlessPending` y `reconcileAcks` comparando `pushBaseVersion`) mejora mucho la experiencia cuando dos personas editan lo mismo y evita que una pantalla abierta reintroduzca `UNRESOLVED_SYNC_VERSION` o pierda cambios hechos durante una subida.
  - **Nota menor (no bloqueante):** En `deleteRow` (`Repositories.kt:258`), un borrado confirmado por REST (`204`) no recibe la nueva `syncVersion` del servidor y guarda `abs(it.syncVersion)`. Si coincidiese con un push previo ya aceptado en el servidor cuyo ACK (`v+1`) llega después, la fila reaparece brevemente en Room hasta que el `pullOnce()` inmediatamente posterior trae el borrado real (`v+2`), sin pérdida ni bloqueo permanente.
- **Un favorito por familia y receta (H16):** La solución en el servidor (procesar `deleted = true` antes que `deleted = false`, recuperar `sameRecipe`, descartar favoritos de recetas borradas) es muy acertada y además desbloquea a la versión 1.4.1 publicada sin actualizarla. Sin embargo, su interacción con Room y `reconcileAcks` en Android introduce **dos fallos de severidad Media** (ver sección de hallazgos): una fila fantasma `discardedFavorite` guardada en Room que puede atascar la cola de borrados pendientes para siempre, y la pérdida silenciosa de un favorito vuelto a marcar sin red durante la subida de su propio borrado.

### 2. Coherencia entre plataformas, documentación y despliegue

- **Documentación vs código:** `docs/superpowers/specs/2026-12-17-lista-compra-manual-design.md:190-203`, `CONTINUAR.md:7361-7395` y `HANDOFF.md` reflejan con precisión lo implementado, salvo la excepción del Hallazgo 2 (donde `reconcileAcks` aún puede pisar un favorito vuelto a marcar sin red durante su borrado en vuelo).
- **Orden de despliegue, migraciones `V21`/`V22` e instrucción del APK:** Correctos. Fusionar en `main` despliega el backend y aplica `V21` (tocando `updated_at` solo en compra) y `V22` (sin tocar `updated_at` en el resto). La instrucción acotada de sincronizar antes la 1.4.1 **únicamente** si se marcaron productos de la compra sin red es exacta y evita subidas innecesarias de copias en versión 0 desde la 1.4.1.
- **Privacidad y aislamiento familiar:** Todas las consultas nuevas con bloqueo en el servidor filtran por `familyId` (`FamilyRepository.findLockedById` se invoca tras `requireEditor`). En Android, los nuevos `findByIds` solo se consultan con IDs del ACK de la familia activa o se filtran por `familyId` en `liveItem`/`liveNote`/`findByRecipeId`.

### 3. Juicio sobre los residuos declarados en `CONTINUAR.md`

Los nueve residuos declarados son **aceptables** para una app familiar:
1. **Menús sin bloqueo:** Aceptable; ningún cliente edita menús sin red.
2. **Alta sin red cuya subida perdió la respuesta y se borra después:** Aceptable; reaparece en el pull y puede volver a borrarse sin pérdida ni fuga.
3. **Listado REST pedido antes de una subida y recibido después:** Aceptable; desfase transitorio hasta la siguiente sincronización, sin pisar datos del servidor.
4. **Subida de foto retiene su receta:** Aceptable; contención acotada a una sola receta durante la subida y evita carreras con el borrado de la receta.
5. **Versiones ya publicadas (1.4.1 y escritorio antiguo):** Aceptable como riesgo transitorio que se cierra al repartir el APK/instalador justo tras desplegar; además el servidor ya desbloquea a 1.4.1 en favoritos.
6. **409 que descarta un cambio propio sin avisar:** Aceptable para cerrar esta tarea; solo afecta a la fila en conflicto y el aviso consta en tareas aparte.
7. **Favorito reenviado tras perder la respuesta y quitado por otro entretanto:** Aceptable; solo ocurre en el caso de reasignación sobre `sameRecipe` tras doble fallo y su efecto máximo es dejar el favorito marcado.
8. **Nota ligada a receta borrada da 400:** Aceptable; Android no crea notas ligadas a recetas y queda documentado.
9. **ID de otra familia rechazado por BD con 500:** Aceptable; PostgreSQL impide la escritura transaccionalmente y `SyncControllerTest.pushingAnIdOfAnotherFamilyDoesNotTouchItsRow` lo protege en las 10 tablas (un rechazo explícito 400/403 puede plantearse aparte, no bloquea).

## Hallazgos

### Introducidos por esta corrección (`f1e4746..5193356`)

- **[Severidad: Media]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:258,1065-1080,1328-1331` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:269` (en interacción con `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:886-888,906-907,918-921,928-932`) — **Un favorito descartado por el servidor (`discardedFavorite`) se guarda en Room como tombstone con `syncVersion = 1L` pese a no existir en PostgreSQL y puede dejar un borrado pendiente atascado para siempre.**
  - **Causa y secuencia:** Cuando el servidor fusiona un alta offline `f-2` con un favorito previo `f-1` (ya activo o restaurado), devuelve `f-2` mediante `discardedFavorite` con `deleted = true`, `syncVersion = 1L` y `updatedAt = Instant.now()` (posterior al `updatedAt` de `f-1`). Android lo persiste en Room junto a `f-1`. Si el usuario desmarca `R` con red (`deleteRow` en `Repositories.kt:258` conserva `f-1.updatedAt`, más antiguo que `f-2.updatedAt`) —o si desmarcó `f-2` durante la subida (`Repositories.kt:1078` tampoco actualiza `f-1.updatedAt`)— y antes del siguiente pull vuelve a marcar `R` sin red, `findDeletedByRecipeId` (`ORDER BY updatedAt DESC LIMIT 1`) elige la fila fantasma `f-2` y la deja en `syncVersion = -1L, deleted = false`. Si el usuario vuelve a quitar el favorito (sin red, o con red recibiendo un 404 que `deleteRow` captura como sin red), `f-2` queda en `deleted = true, syncVersion = -1L`. En cada sincronización posterior, Android sube el borrado de `f-2`, el servidor responde sin ACK porque `f-2` no existe en BD (`SyncService.java:886`) y Android no limpia `pendingFavoriteDel`. El mismo bucle infinito se produce si `f-2` fue descartado por receta borrada (`SyncService.java:906-907`), falla el `pullOnce` inmediato y el usuario marca y desmarca sin red antes del siguiente pull. Una vez atascada, `f-2` dispara `sync/push` en cada sincronización para siempre y, si el usuario pasa a `MEMBER`, falla con `403` indefinidamente.
  - **Propuesta mínima:** En `SyncRepository.pushThenPullLocked` (`Repositories.kt:1065-1080`): (1) eliminar con `deleteById` cualquier `favoriteAck` borrado cuyo `recipeId` venga acompañado en la misma respuesta por otro favorito (el real del servidor) en vez de guardarlo en Room; (2) aplicar a `pendingFavoriteDel` sin ACK el mismo descarte que `forgetDeletesUnknownToServer` (si `current[it.id] == it`, `deleteById(it.id)`). Además, en `deleteRow` (`Repositories.kt:258`) y en `Repositories.kt:1078`, actualizar `updatedAt = Instant.now().toString()`. Cubrir con prueba en `ConcurrentEditSyncTest`.

- **[Severidad: Media]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:219` (en interacción con `Repositories.kt:1328-1331`) — **Volver a marcar un favorito sin red mientras se está subiendo su borrado se pierde silenciosamente al llegar el ACK.**
  - **Causa y secuencia:** Si `f-1` tiene un borrado pendiente (`deleted = true, syncVersion = -3L`) y durante el `sync/push` el usuario vuelve a marcar la receta sin red, `FavoriteRepository.toggle` reutiliza `f-1` con `deleted = false, syncVersion = -3L` (`dirtyVersion(-3L)`). Al llegar el ACK del borrado (`f-1, deleted = true, syncVersion = 4L`), en `reconcileAcks` la condición `base > ack.syncVersion` (`3 > 4`) es falsa y entra en `ack.deleted -> ack`, pisando el estado local `deleted = false` con el borrado confirmado (a diferencia del caso con red probado en `ConcurrentEditSyncTest.kt:319-331`).
  - **Propuesta mínima:** En `reconcileAcks` (`Repositories.kt:219`), distinguir el ACK de un borrado propio frente al borrado remoto de un alta reenviada: no aplicar `ack.deleted -> ack` cuando `sentById[ack.id]?.deleted == true && now != null && !now.deleted`, dejando que caiga al `else` (`withVersion(now, dirtyVersion(ack.syncVersion))`) para conservar `deleted = false` sobre `-4L` y subirlo en la siguiente sincronización. Añadir prueba en `ConcurrentEditSyncTest`.

### Anteriores a esta corrección (diferidos, sin cambios)

- **[Severidad: Baja]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingEditors.kt:144-169` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasViewModel.kt:91-92` — (Diferida) Error de validación en `SnackbarHost` detrás del diálogo modal y mensaje sin topes.
- **[Severidad: Baja]** `desktop/src/main/java/org/gipsybuho/recetasfamiliares/core/HelpContent.java:63` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:131,208,658,683` — (Diferida) Texto de ayuda F1 desalineado con `OWNER`/`ADMIN` y `ex.getMessage()` crudo.
- **[Severidad: Baja]** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/ui/RecetasApp.kt:871-891` y `desktop/src/main/java/org/gipsybuho/recetasfamiliares/ui/ShoppingListView.java:688-702` — (Diferida) «Compartir» y «Exportar» omiten `note` y formato homogéneo de cantidad/unidad.

## Validación ejecutada y no ejecutada

- **Ejecutada por Google Antigravity (solo lectura, sin ejecutar comandos ni modificar archivos):**
  - Lectura íntegra de las entradas en `.superpowers/revision-5/`: `encargo-antigravity.md`, `diff-ronda.patch` (827 líneas), `diff-correccion.patch` (2703 líneas, cubriendo `6e16e80..5193356`), `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json` e `informe-anterior.md`.
  - Lectura íntegra de las fuentes en `.superpowers/revision-5/fuentes/`: `SyncService.java`, `FamilyRepository.java`, `FavoriteRecipeService.java`, `ShoppingListService.java`, `Repositories.kt`, `Daos.kt`, `Entities.kt`, `SyncControllerTest.java` (líneas 600–1835), `ConcurrentEditSyncTest.kt`, `especificacion.md`, `CONTINUAR.md` (sección vigente, líneas 7250–7403) y `HANDOFF.md`.
  - Consulta de gobernanza y estado: `docs/operations/modelos-multiagente.md`, `docs/operations/piloto-gobernanza.md`, `HANDOFF.md` y `.agents/review-ledger.yaml`. No se leyó ningún informe de otro agente sobre esta tarea.
  - No se releyó `diff-completo.patch` completo porque el tramo `e9bb55a..6e16e80` ya fue auditado en `informe-anterior.md` y todo lo posterior consta en `diff-correccion.patch` y `fuentes/`.
- **Ejecutada por Claude Code (según `evidencia.json`, `tests.txt` y `scan.txt`; no ejecutada ni verificada por Google Antigravity):**
  - Evidencia sobre `5193356de60ad736b48595827b4010eb1a5ac26a` (`ran_at: 2026-12-22T12:04:32.698Z`):
    - `backend`: `mvn -B -f backend/pom.xml test` → `exit_code: 0` (`625743 ms`, 279 pruebas según `tests.txt`).
    - `desktop`: `mvn -B -f desktop/pom.xml test` → `exit_code: 0` (`6758 ms`, 174 pruebas, 1 omitida según `tests.txt`).
    - `android`: `gradle testDebugUnitTest --rerun-tasks` → `exit_code: 0` (`36801 ms`, 226 pruebas y `assembleDebug` correcto según `tests.txt`).
  - Rojo previo registrado en `tests.txt` para H14–H18 en `SyncControllerTest` y H15–H16 en `ConcurrentEditSyncTest`.
  - Escaneo de seguridad (`scan.txt`, 2026-12-22 13:15:49): Semgrep 0 hallazgos (5 packs locales); TruffleHog 0 secretos verificados (3 falsos positivos conocidos `https://user:********@example.test`), salida 0.
- **No ejecutada por Google Antigravity:**
  - Ningún comando de terminal, compilación, suite de pruebas ni recálculo del SHA-256 de `evidencia.json` (solo contraste textual del hash entre `encargo-antigravity.md` y `.agents/review-ledger.yaml`).
  - Escaneo propio con Semgrep o TruffleHog.
  - Pruebas manuales en emulador Android, escritorio JavaFX ni despliegue real de `V21`/`V22` en Hetzner (pendientes de orden del usuario).
  - iOS (fuera de ámbito por decisión del usuario).

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**
