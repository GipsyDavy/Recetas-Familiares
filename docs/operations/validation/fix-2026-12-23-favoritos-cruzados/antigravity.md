Commit: 1b40d0840b32c2e878c3b630bfd04240d232694c
Evidencia-SHA256: d71920ea3307d7c141d5c798bedcde6c0b9dbf699ac96b1ad46f17f4aed5a098
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión independiente de diseño y riesgo (ronda 3 de 3, la última) de `fix-2026-12-23-favoritos-cruzados` (`aea0fb2a..1b40d084`, corrección desde `a57d0696`, solo Android, sin cambios de servidor ni de contrato, Room 4 → 5). Revisión en solo lectura sobre `C:/tmp/w22/.superpowers/revision-29/`, sin modificar archivos, ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** El único hallazgo bloqueante de la ronda 2 (**R120**) queda resuelto de forma simple y proporcionada, sin regresar R100, R101, R110 ni R111; **R121** es anterior al rango y está bien aplazado. Se registra un único hallazgo nuevo de severidad **Baja** (**H130**, parpadeo o estado temporal desmarcado sin pérdida de datos en una cadena de tres fallos al reaparecer el patrón de `57f2e1c` en `settledMarks`), aplazable a una tarea posterior.

---

## Estado de los hallazgos de la ronda 2 (`a57d069`)

| ID | Severidad (ronda 2) | Origen | Estado en `1b40d08` | Comprobación directa en código y pruebas |
|---|---|---|---|---|
| **R120** | Alta (Codex) | Regresión introducida en `a57d069` | **Resuelto** | En `applyPullPage` (`Repositories.kt:895-902`), `favorites` vuelve a calcularse mediante `merged(pulledFavorites, pendingFavorites)...map { unmarkedAfterwards(...) }` antes de evaluar `marksSatisfiedBy(it, pendingFavorites)` sobre `favorites` (no sobre `pulledFavorites`). Así, si existe una retirada local sin confirmar (`F`, versión `-3`) y la descarga previa aún devuelve `F` activo en versión `3` mientras el servidor termina de confirmar la retirada anterior (`SyncService.pull` es `readOnly` sin bloqueo de familia y con `CURSOR_OVERLAP` de 30 s, `SyncService.java:131-139`), `mergePulled` protege la retirada (`base == remote.syncVersion`), `favorites` queda vacía y la nueva marca `B` no se descarta. Suben ambas; al confirmar el servidor la retirada tardía (`v4`), el lote recibe 409, la recuperación asume `F(v4, deleted)` y el reintento sube `B`, dejando `F(v5, active)` en ambos lados. `applyAcks` (`Repositories.kt:1372-1386`) conserva con razón la decisión previa a `reconcileAcks`, porque `SyncService.push` serializa por familia (`familyRepository.findLockedById`, `SyncService.java:272`). Cubierto por `ConcurrentEditSyncTest.kt:1443-1490` (prueba dirigida de R120 y de retirada+marca sin subir) y por `FavoriteSyncSequencesTest.kt:46-50, 68-72, 107-112, 122-125, 141, 216-220, 225, 349-364` (`Step.PUSH_ARRIVES_LATE`, 1.728 secuencias × 5 estados iniciales = 8.640 nominales). |
| **R121** | Media (Codex) | Anterior a esta tarea (ya en `aea0fb2`) | **Bien aplazado** | `StockScreens.kt:416-417` usa `quantity.toDoubleOrNull()` y `lowStockThreshold.toDoubleOrNull()`, que convierten entradas como `"1,5"` en `null` y borran silenciosamente la cantidad previa al guardar. Comprobado en `diff-tarea.patch` que esta tarea no modifica esas líneas (solo ajusta `onSave` para no cerrar el formulario si falla la validación del repositorio). Está anotado en `HANDOFF.md:65` y conviene incorporarlo a `docs/roadmap.md` al cerrar para una tarea posterior de validación de formularios. |

Siguen resueltos sin regresión los hallazgos previos de la cadena (**R100/H100**, **R101/H101**, **H102**, **R110/H110** y **R111**) y vigentes los aplazamientos anteriores ya documentados: **R113** (Alta, anterior, tarea H prioritaria propia tras el sprint 2.2), **R112** (Media, anterior, sprint 2.3), **R92** (anterior, sprint 6.2), **H91** (dos textos de `docs/roadmap.md:19, 21`, al cerrar), **H83 punto 2**, **R55/R66**, avisos de conflicto y **R31/R33** (sprint 2.3), e **iOS** (fuera de ámbito por decisión del usuario).

---

## Valoración de no persistir retiradas enviadas frente a la propuesta de Codex

La decisión de revertir `applyPullPage` en lugar de persistir las retiradas de favoritos enviadas es **razonable y claramente la opción más proporcionada**:

- **Complejidad ahorrada:** registrar retiradas en `sent_changes` obligaría a mezclar borrados con huellas de contenido (con un valor centinela o un cambio de esquema adicional a Room 6) y a blindar cuatro funciones (`sentFromHere`, `settledMarks`, `unmarkedAfterwards` y `forgetSettled`) frente a falsos positivos.
- **Beneficio real limitado del estado extra:** el residuo (1) («quitar y volver a marcar sin red, el envío no llega y otra persona quita la receta entretanto») **ya ocurría incluso en `a57d069`** siempre que el favorito no hubiera cambiado en los últimos 30 segundos (`CURSOR_OVERLAP`), porque la descarga incremental no lo devolvía y ambas operaciones subían igual, y también cuando otra persona lo quitaba antes de recuperar la red. Persistir retiradas solo evitaría el residuo (1) en la franja muy estrecha en que el favorito aún entra en la ventana de 30 s, la retirada nunca se intentó enviar y la subida posterior se pierde justo cuando otra persona lo quita; además, desde el punto de vista familiar, el usuario acaba de volver a marcar la receta en su teléfono.
- **Coste operativo despreciable:** subir retirada + marca cuando coinciden en Room solo suma +2 versiones en el servidor para esa receta concreta y no dispara avisos de actividad (`SyncService.java:309-313`).

---

## Hallazgos nuevos (desde H130)

### H130 — Baja — Descartar la marca en `settledMarks` mientras la retirada local sigue en conflicto puede mostrar la receta desmarcada temporalmente hasta la recuperación del 409

**No impide aprobar. Aplazable a una tarea posterior.**

- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:895-902, 915, 943-949`.
- **Origen:** Reaparece en `1b40d08` al devolver `marksSatisfiedBy` después de `mergePulled` (ya estaba presente en `57f2e1c` y `5d2a277`; en `a57d069` quedaba oculto porque `alreadyMarked` sobrescribía antes de `mergePulled`).
- **Escenario concreto:**
  1. Receta `r-1` marcada y sincronizada en ambos lados (`f-1`, `syncVersion = 3`, `deleted = false`).
  2. Sin sincronizar entre medias, la persona quita y vuelve a marcar `r-1`: Room queda con `f-1(syncVersion = -3, deleted = true)` y `b-1(syncVersion = 0, deleted = false)`. La pantalla muestra la receta **marcada**.
  3. Sincronización 1: `remarkedFavorites` (`Repositories.kt:992-998`) guarda en `sent_changes` `(id = "b-1", resultVersion = 5)`. La subida llega al servidor (`f-1` pasa a `v4` borrado y `v5` activo), pero **la respuesta se pierde** (`IOException`).
  4. Sincronización 2: la descarga previa (`protectPending = true`) trae `f-1(syncVersion = 5, deleted = false)` (o `v7` activo si otra persona lo quitó y volvió a marcar).
  5. En `applyPullPage` (`Repositories.kt:898-902`):
     - `merged` detecta conflicto (`base = 3 != 5`, `sentFromHere(f-1)` es `false` porque en `sent_changes` figura `b-1`, y `protectPending = true`), así que devuelve `favorites = emptyList()` y **mantiene `f-1(syncVersion = -3, deleted = true)` en Room**.
     - A continuación, `pulledFavorites.flatMap { settledMarks(it, pendingFavorites, sent) }` ve `remote = f-1(v5, active)` con `5 >= 5` y **descarta `b-1`** (`b-1(syncVersion = 1, deleted = true)`), y `forgetSettled` (`Repositories.kt:915`) borra su fila de `sent_changes`.
  6. Al confirmar esa transacción, Room queda con `f-1` y `b-1` ambos `deleted = true`: `FavoriteRepository.isFavorite("r-1")` pasa a emitir **`false` (desmarcada)** aunque en el servidor está marcada y la persona la dejó marcada.
  7. Si la red sigue disponible, la subida inmediata de `f-1(base = 3)` recibe 409 y la recuperación escribe `f-1(v5, active)`, provocando solo un parpadeo visual (desmarcada → marcada). Si la red se corta justo entre la descarga previa y la subida (o el proceso se detiene ahí), la receta **se ve desmarcada** mientras no haya otra sincronización, y reaparece marcada al sincronizar de nuevo (o impide desmarcarla mientras tanto). No hay pérdida de datos en el servidor porque `f-1(base = 3)` siempre choca con 409 frente a `v5`.
- **Matiz sobre las 4 mutaciones declaradas sin efecto observable:** el encargo indica que cambiar `>=` por `>` en `settledMarks` no cambia nada observable porque cuando la receta está marcada en el servidor ya decide `marksSatisfiedBy`. En el caso normal sin retirada local pendiente es cierto; en este escenario con `f-1` pendiente de retirada en una descarga protegida, `favorites` está vacía, `marksSatisfiedBy` no corre y es `settledMarks` quien descarta `b-1` prematuramente.
- **Propuesta mínima:** en `settledMarks` (`Repositories.kt:943-949`), añadir `if (!remote.deleted) return emptyList()` (o exigir `remote.deleted` en el filtro). Cuando el favorito remoto está activo y entra en Room, `marksSatisfiedBy` sobre `favorites` ya descarta `b-1` en la misma transacción en que activa `f-1` (también tras la recuperación del 409); cuando está activo pero bloqueado por un conflicto en descarga protegida, mantener `b-1` evita el parpadeo y el estado falsamente desmarcado hasta que la recuperación del 409 resuelva ambos atómicamente. Si mientras tanto otra persona quita la receta (`v6, deleted = true`), `remote.deleted` es `true` y `6 >= 5`, por lo que `settledMarks` la sigue descartando.

---

## Valoración integral de diseño y riesgo (rango completo `aea0fb2..1b40d08`)

- **Qué ve y qué conserva cada persona (con red, sin red, respuesta perdida y cambios simultáneos):**
  - Favoritos, despensa, notas, recetas (con ingredientes y pasos) y listas de la compra se escriben primero en Room en transacción y suben por una única vía (`SyncRepository`), eliminando las llamadas REST paralelas sin versión (`RecetasApi.kt`, `ApiDtos.kt`). Los permisos son coherentes con el servidor (`OWNER`/`ADMIN` en `SyncService.requireEditor`; 403 explicado en `RecetasViewModel.kt:103-109, 845-856` y sin bloquear el cursor del pull).
  - No reaparecen ingredientes ni pasos sustituidos por el servidor ni de recetas borradas (`Daos.kt:57-62`, `Repositories.kt:890, 998-1001, 1322-1337`), y las notas asociadas a una receta cuyo borrado aún no se ha confirmado conservan su enlace en Room hasta confirmación (`Repositories.kt:904-913, 1089-1109`).
  - Los cambios posteriores a una subida cuya respuesta se perdió se conservan frente a 409 gracias a `sent_changes` y a `pushBaseVersionOrNew` (`baseSyncVersion = 0` en altas locales), sin pisar ediciones posteriores de otra persona.
  - Los residuos de favoritos inevitables sin cambio de contrato siguen acotados y declarados en `HANDOFF.md:36-44`, a los que se suma el parpadeo/estado transitorio **H130** (Baja).
- **Actualización desde la 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - `MIGRATION_4_5` (`AppContainer.kt:102, 128-133`), `SentChangeEntity` (`Entities.kt:155-156`), `RecetasDatabase` (`RecetasDatabase.kt:18-21, 36`) y `5.json` coinciden exactamente en tabla, columnas, afinidades, nulabilidad y clave primaria compuesta `(id, resultVersion, content)`, sin tocar las tablas de la versión 4. `UpgradeSyncTest.kt:199-213` valida la conservación de pendientes desde esquema 4.
  - Límites declarados y aceptables: lo enviado con respuesta perdida bajo la 1.5.0 no figura en `sent_changes`, no se ha probado una actualización sobre la APK real 1.5.0 instalada y, una vez publicada con Room 5, volver atrás requiere una versión posterior con Room ≥ 5.
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - `sent_changes` guarda solo `(id, resultVersion, sha256, familyId)`, sin texto claro adicional; todas sus lecturas y purgas filtran por `familyId` (`Daos.kt:406-432`) y la tabla se depura en cada descarga (`forgetSettled`) y ante rechazos 4xx (`forget(remembered)` bajo `acceptsAcks`).
  - Al cerrar sesión, borrar cuenta, cambiar o reiniciar servidor con sesión abierta, o entrar con otra cuenta o servidor, `database.clearAllTables()` vacía también `sent_changes`, protegido por `pendingWipe` y `cacheGeneration` (`RecetasViewModel.kt:238-256, 305-371`, `Repositories.kt:372-383`).
  - Siguen pendientes fuera de este rango los riesgos anteriores de sesión/aislamiento ya identificados: **R113** (tarea H prioritaria siguiente) y **R92** (sprint 6.2).
- **Proporcionalidad:**
  - El cambio final de la ronda 3 es mínimo (`+6 / -4` líneas en `Repositories.kt`), cierra la regresión R120 sin añadir estado persistente ni tocar el servidor o contratos, y refuerza las pruebas con `PUSH_ARRIVES_LATE`.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` describe con precisión el código de `1b40d08`, la resolución de R120, el aplazamiento de R121, las 395 pruebas, las 28/32 mutaciones, los residuos conocidos (incluidos los dos nuevos de la ronda 2/3), lo probado y lo no probado, y las autorizaciones vigentes del usuario. Como único matiz ya citado, la frase sobre las 4 mutaciones «no cambian nada observable» (`HANDOFF.md:31`) tiene el matiz menor de **H130** respecto a `>=` por `>` en `settledMarks`.
  - En `docs/roadmap.md:19, 21` (fuera de `owned_paths`) siguen pendientes los dos textos de **H91** previstos para el commit de cierre; en ese mismo cierre conviene anotar también **R113** (tarea H prioritaria tras 2.2), **R112** (sprint 2.3), **R121** (validación de formularios de despensa) y, si se desea seguir, **H130** (Baja).

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Nada.
- **Para el commit de cierre o tareas posteriores (fuera de esta tarea):**
  - **Commit de cierre (fuera de `owned_paths`):** actualizar `docs/roadmap.md:19, 21` (**H91**) y registrar **R113**, **R112**, **R121** y (opcionalmente) **H130**.
  - **Tarea H prioritaria tras el sprint 2.2 (antes de publicar la próxima versión de Android):** corregir **R113** (capturar propietario de familia/sesión al abrir formularios de alta de despensa y notas).
  - **Sprints y tareas posteriores:** **R112**, avisos de conflicto y **R31/R33** (sprint 2.3); **R121** (validación de cantidades con coma en `StockForm`); **H130** (exigir `remote.deleted` en `settledMarks`); **R92** y pendientes al cerrar sesión o cambiar de familia (sprint 6.2); **H83 punto 2** y **R55/R66** (sin sprint); **iOS** (fuera de ámbito por decisión del usuario).
- **Decisiones reservadas al usuario:** subir a remoto, abrir PR, fusionar en `main`, compilar/firmar y desplegar requieren nueva orden expresa del usuario una vez completada también la ronda 3 de Codex.

---

## Validación

- **Ejecutada (inspección en solo lectura sobre `C:/tmp/w22/.superpowers/revision-29/`, sin ejecutar comandos):**
  - Lectura íntegra de `diff-correccion.patch` (`a57d069..1b40d08`, 269 líneas), `anterior-codex.md`, `anterior-antigravity.md`, `log.txt`, `evidencia.json` (`commit: 1b40d0840b32c2e878c3b630bfd04240d232694c`, `base_commit: aea0fb2afa9ba433e1673e4e442d965d8375f9cc`, 21 rutas Android en `owned_paths`, `supersedes: ["fix-2026-12-23-cambios-perdidos-altas", "fix-2026-12-23-cambios-perdidos-sync"]`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `292116 ms`), `tests.txt` (suma independiente comprobada sobre las 36 clases: **395 pruebas**, 0 omitidas, 0 fallos, 0 errores), `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes) y los hunks de producción y esquema `5.json` de `diff-tarea.patch`.
  - Lectura de las fuentes completas relevantes en `fuentes/`: `Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `StockScreens.kt`, `NotesScreens.kt`, `ShoppingEditors.kt`, `SyncService.java`, `HANDOFF.md`, `roadmap.md`, `FavoriteSyncSequencesTest.kt`, `ConcurrentEditSyncTest.kt` (tramo relevante), `UpgradeSyncTest.kt`, `FavoriteAndNoteRepositoryOfflineTest.kt`, `StockRepositoryOfflineTest.kt`, `SyncRepositoryE2eTest.kt` y `RecipeSaveTest.kt`.
  - Comprobación analítica de la interacción entre `mergePulled`, `unmarkedAfterwards`, `settledMarks`, `marksSatisfiedBy`, `applyAcks`, `SyncService.push`/`pull` y las 4 mutaciones declaradas sin efecto observable.
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación de APK, mutaciones (28/32 declaradas por el implementador), Semgrep, TruffleHog, `owasp-compliance-checker` ni el cálculo local del SHA-256 de `evidencia.json` (se toma el indicado en el encargo), por la restricción de solo lectura. No se emite un PASS propio de cumplimiento OWASP.
  - Según declara `HANDOFF.md:32-34, 51`: la prueba en emulador API 33 contra servidor y base de pruebas corresponde a `02c28a5` (ronda 1 de la tarea anterior) y no se ha repetido sobre `1b40d08`; tampoco se ha probado en móvil real, compilación release ni actualización sobre la 1.5.0 instalada real.
  - iOS queda fuera de ámbito por decisión expresa del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

R120 queda resuelto con una corrección mínima y proporcionada, R121 bien aplazado y solo aparece una reserva menor no bloqueante (**H130**, Baja), por lo que la revisión cierra como **`APROBADA_CON_RESERVAS`**. Queda pendiente la ronda 3 de Codex y, con ambas revisiones favorables, el permiso expreso del usuario para subir, abrir PR y fusionar.
