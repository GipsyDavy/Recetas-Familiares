Commit: 101de8a9bb726a345178641abb371e678dd32dc6
Evidencia-SHA256: 85ea7e402edd89256df6c5abfdecd8da557d80131c6d70c52405a8800eb945df
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión independiente de diseño y riesgo (ronda 1 de 3) de `fix-2026-12-23-favoritos-remarcados` (`aea0fb2a..101de8a9`, corrección desde `1b40d084`, solo Android, sin cambios de servidor ni de contrato, Room 4 → 5). Revisión en solo lectura, sin modificar archivos, ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** El único hallazgo bloqueante de la tarea anterior (**R130**, Alta), su pareja en pruebas (**R131**, Media) y mi reserva previa (**H130**, Baja) quedan resueltos con un cambio mínimo y proporcionado (`remote.deleted &&` en `settledMarks`), sin regresar R90, R100, R101, R110, R111 ni R120. Se registran dos observaciones menores no bloqueantes (**H140** y **H141**, ambas de severidad **Baja**), surgidas al auditar la ampliación de `looksLikeOurLostMark()` y el vaciado de `sent_changes` tras `forgetUnsentDeletes`.

---

## Estado de los hallazgos de la tarea anterior (`1b40d08`)

| ID | Severidad previa | Origen | Estado en `101de8a` | Comprobación directa en código y pruebas |
|---|---|---|---|---|
| **R130** | Alta (Codex) | Introducido en el rango (expuesto de nuevo en `1b40d08`) | **Resuelto** | `settledMarks` (`Repositories.kt:944-950`) exige ahora `remote.deleted` (línea 948). Si el usuario quita y vuelve a marcar dos veces una receta ya marcada (`f-1(v3)`), el primer envío (`b-1`) no llega y el segundo (`c-1`) llega con respuesta perdida (dejando `f-1(v5, activo)` en el servidor y `(b-1, 5)` y `(c-1, 5)` en `sent_changes`), la descarga previa protegida ya no descarta `c-1` porque `remote.deleted` es `false`. Al chocar `f-1(base=3)` con 409, la recuperación acepta `f-1(v5, activo)`, `unmarkedAfterwards` (`Repositories.kt:926-937`) ve que `findAllByRecipeId` contiene todavía `c-1` (no está vacía) y no convierte `f-1` en retirada, y `marksSatisfiedBy` (`Repositories.kt:956-958`) descarta `c-1` en la misma transacción en que `f-1(v5, activo)` entra en Room. El reintento solo sube `b-1(0, deleted=true)` (ignorado por el servidor y borrado por `forgetUnsentDeletes`), quedando `f-1(v5, activo)` en ambos lados y cero pendientes. Cubierto por `ConcurrentEditSyncTest.kt:1512-1539`. Si otra persona quitó el favorito entremedias (`v6, deleted=true`), `remote.deleted` es `true` y `6 >= 5`, así que `settledMarks` sigue descartando `c-1` (R90 intacto). |
| **H130** | Baja (Antigravity) | Misma causa que R130 | **Resuelto** | Con el mismo requisito `remote.deleted` en `Repositories.kt:948`, en el escenario de un solo reenvío con respuesta perdida (`f-1(-3)` y `b-1(0, activo)`) la descarga previa protegida ya no descarta `b-1` mientras `f-1(v5, activo)` queda fuera de `favorites`: el corazón no parpadea ni queda falsamente desmarcado si la red se corta antes de la recuperación del 409. Cubierto por `ConcurrentEditSyncTest.kt:1541-1558` y por la aserción de pantalla tras cada paso en `FavoriteSyncSequencesTest.kt:233`. |
| **R131** | Media (Codex) | Cobertura de pruebas en el rango | **Resuelto** | Se añaden las pruebas dirigidas de R130 (`ConcurrentEditSyncTest.kt:1512-1539`) y H130 (`ConcurrentEditSyncTest.kt:1541-1558`), más dos comprobaciones que habían dejado de atrapar mutaciones (`ConcurrentEditSyncTest.kt:1384-1385, 1414-1431`, commit `101de8a`). `FavoriteSyncSequencesTest.kt` añade `Step.TOGGLE_TWICE` (líneas 50, 188), amplía el recorrido de 3 pasos a 13 tipos (`2.197` secuencias × 5 puntos de partida), añade un segundo recorrido de 4 pasos con 9 tipos (`6.561` secuencias × 5 puntos de partida, líneas 137-143) y comprueba `shown() == wanted` tras cada paso una vez tocado (línea 233). Las 4 mutaciones supervivientes de las 33 declaradas están bien justificadas analíticamente: con `remote.deleted` exigido, la paridad de versiones en el servidor (impar = activo, par = borrado; `expected` en `remarkedFavorites` siempre impar) hace realmente equivalente `>=` y `>` en `settledMarks`; quitar `!mark.deleted` en `settledMarks` o `marksSatisfiedBy` solo ahorra envíos de retiradas desconocidas por el servidor; e incluir vivos en `removed` de `unmarkedAfterwards` no tiene efecto porque `findAllByRecipeId(...).isEmpty()` sigue siendo `false`. |

Siguen vigentes y bien aplazados los pendientes anteriores a este cambio ya documentados: **R113** (Alta, anterior: `StockRepository.create` y `FamilyNoteRepository.create` usan la familia activa al guardar en vez de la de apertura; tarea H propia tras el sprint 2.2 y antes de publicar Android), **R112** (Media, anterior, sprint 2.3), **R121** (Media, anterior: `toDoubleOrNull()` en `StockScreens.kt:416-417` borra cantidades con coma como `"1,5"`, sin sprint), **R92** (anterior, sprint 6.2), **H91** (textos de `docs/roadmap.md:19, 21`, al cerrar), **H83 punto 2**, **R55/R66**, avisos de conflicto y **R31/R33** (sprint 2.3), e **iOS** (fuera de ámbito por decisión del usuario).

---

## Valoración de las dos decisiones consultadas

1. **No persistir las retiradas de favoritos enviadas (propuesta previa de Codex):** sigue siendo una decisión **razonable y proporcionada**. Evita ampliar `sent_changes` con borrados o centinelas (o añadir otra tabla/migración) y complicar `sentFromHere`, `settledMarks`, `unmarkedAfterwards` y `forgetSettled`. El residuo que evitaría (quitar y volver a marcar sin red, fallo de envío y retirada concurrente de otra persona) ya era posible fuera de la ventana de 30 s de `CURSOR_OVERLAP` y además coincide con la última acción intencional del usuario en su móvil. R130 y H130 han quedado resueltos sin estado persistente adicional.
2. **Ampliación de `looksLikeOurLostMark()` en `FavoriteSyncSequencesTest.kt:265-266`:** el caso añadido (`server.version + 2` cuando `server.isMarked`) corresponde **exactamente al mismo residuo ya declarado**, no a uno nuevo: si la receta estaba marcada (`v1`), una pareja retirada+marca perdida dejaba `v3` (`v1 → v2 borrado → v3 activo`), que es indistinguible en fila, identificador y versión de otra persona que la quite (`v2`) y la vuelva a marcar (`v3`).
   - En las secuencias **comprometidas de 3 y 4 pasos** no tapa ningún fallo real de `settledMarks` ni de `marksSatisfiedBy`; sin embargo, al auditarla al detalle sí aparecen dos matices menores (**H140** y **H141**, ambos **Baja** y no bloqueantes).

---

## Hallazgos nuevos (desde H140)

### H140 — Baja — `looksLikeOurLostMark()` no filtra `sent_changes` por los identificadores pendientes en `pending()`, lo que causa omisiones falsas a partir de 5 pasos

**No impide aprobar. Aplazable (o corregible si se amplía la profundidad de la prueba).**

- **Ubicación:** `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/FavoriteSyncSequencesTest.kt:265-266` (en interacción con `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1298-1301`).
- **Origen:** Introducido en este cambio al ampliar `looksLikeOurLostMark()` y realizar el barrido de 5 y 6 pasos (la condición sin filtrar por `id` venía de `fix-2026-12-23-favoritos-cruzados`, pero no llegaba a activarse en 3 ni en 4 pasos).
- **Escenario concreto:**
  1. En `pushThenPullLocked` (`Repositories.kt:1298-1301`), el `pullOnce` posterior a la subida ejecuta `forgetSettled(familyId)` mientras la marca quitada sin confirmar (`b-1`, `syncVersion = 0, deleted = true`) todavía está en `favorite_recipes`, y solo **después** la borra con `forgetUnsentDeletes(unmarked)`. Por ello, la fila `(b-1, resultVersion)` permanece como huérfana inofensiva en `sent_changes` hasta la siguiente descarga.
  2. En una secuencia de 5 pasos (como las ejecutadas en la copia fuera de la suite comprometida, o si algún día se sube `length` a 5): `Start.REMOVED` (`f-1(v2, deleted)`) → `TOGGLE` (`b-1(0, active)`) → `PUSH_NEVER_ARRIVES` (guarda `(b-1, 3)` en `sent_changes`) → `TOGGLE` (`b-1(0, deleted)`) → `SYNC` (borra `b-1` con `forgetUnsentDeletes`, dejando `(b-1, 3)` huérfana en `sent_changes`) → `TOGGLE_TWICE` (crea `c-1(0, deleted)`, nunca enviada).
  3. En `finish(MARKED_BY_ANOTHER)`: `pending()` contiene `[c-1(0, deleted)]` y `sent_changes` contiene `(b-1, 3)` con `3 == server.version (2) + 1`. `looksLikeOurLostMark()` devuelve `true` y **omite la comprobación**, aunque `unmarkedAfterwards` (`Repositories.kt:929-930`) sí filtra por `change.id in removed` y en producción conservaría correctamente el favorito de la otra persona (`c-1` no está en `sent_changes`).
  4. En las pruebas comprometidas de 3 y 4 pasos se ha comprobado que no existe secuencia más corta de 5 pasos que deje esa huérfana junto a un borrado local pendiente, por lo que no oculta fallos en los tests actuales. En producción la fila huérfana en `sent_changes` es inocua (nunca coincide con filas vivas ni con `removed`, se limpia en la siguiente descarga y al cerrar sesión).
- **Propuesta mínima:** restringir `looksLikeOurLostMark()` a los identificadores que realmente evalúa `unmarkedAfterwards`:
  ```kotlin
  private suspend fun looksLikeOurLostMark(): Boolean {
      val pending = pending()
      if (pending.isEmpty() || !pending.all { it.deleted }) return false
      val unsentDeletes = pending.filter { it.syncVersion == 0L }.map { it.id }.toSet()
      val target = server.version + if (server.isMarked) 2 else 1
      return database.sentChangeDao().findAll(FAMILY_ID).any { it.id in unsentDeletes && it.resultVersion == target }
  }
  ```

### H141 — Baja — Si la descarga inmediata tras confirmar la retirada de un favorito falla, una marca previa que nunca llegó puede seguir quitando una marca posterior de otra persona

**No impide aprobar. Aplazable (subcaso extremo del residuo ya declarado).**

- **Ubicación:** `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:1298-1301, 1373-1386` y `android/app/src/test/java/org/gipsybuho/recetasfamiliares/data/repository/FavoriteSyncSequencesTest.kt:265-266`.
- **Origen:** Anterior a `101de8a` dentro del rango `aea0fb2..101de8a` (visible ahora con la secuencia de 4 pasos que incluye `TOGGLE_TWICE` y `SYNC_WITHOUT_THE_LAST_PULL`).
- **Escenario concreto:**
  1. Receta marcada en ambos lados: `f-1(v1, active)`.
  2. La persona quita y vuelve a marcar (`f-1(-1, deleted)`, `b-1(0, active)`), intenta sincronizar y el envío **no llega** (`(b-1, 3)` queda en `sent_changes`).
  3. La persona quita el favorito (`f-1(-1, deleted)`, `b-1(0, deleted)`) y sincroniza: la subida **sí llega** y el servidor responde 200 OK con el ACK `f-1(v2, deleted = true)` (lo que demuestra que `b-1` nunca llegó, porque si no `f-1(base=1)` habría devuelto 409). Sin embargo, la descarga inmediata posterior (`Repositories.kt:1298`) falla por corte de red (`SYNC_WITHOUT_THE_LAST_PULL`), de modo que `forgetUnsentDeletes([b-1])` (línea 1301) no llega a ejecutarse.
  4. Antes de la siguiente sincronización, otra persona marca la receta en el servidor (`f-1(v3, active)`).
  5. En la sincronización siguiente, como `b-1(0, deleted)` y `(b-1, 3)` siguen en Room, `unmarkedAfterwards` reconoce `v3 == 3` y quita el favorito de la otra persona (`v4, deleted`), aunque el ACK `f-1(v2, deleted)` ya había probado en el paso 3 que `b-1` no existió en el servidor. En la prueba de 4 pasos, `looksLikeOurLostMark()` excluye también esta secuencia.
- **Impacto:** muy bajo; exige cinco eventos encadenados (remarcado con envío fallido, retirada, subida con éxito seguida de caída de red justo antes del `pullOnce` inmediato, y marca concurrente de otra persona antes del reintento) y el efecto es reversible (volver a tocar el corazón), sin pérdida de recetas ni datos familiares.
- **Propuesta mínima (opcional, fuera de esta tarea):** en `applyAcks` (`Repositories.kt:1384-1386`), olvidar también las retiradas sin confirmar (`syncVersion == 0L, deleted = true`) cuya receta ya ha recibido en ese mismo lote un ACK borrado (`deleted = true`) con otro identificador (y purgar su fila de `sent_changes`).

---

## Valoración integral de diseño y riesgo (rango completo `aea0fb2..101de8a`)

- **Qué ve y qué conserva cada persona (con red, sin red, respuesta perdida y cambios simultáneos):**
  - Favoritos, despensa, notas, borrados de recetas y listas de la compra se persisten primero en Room en transacción y se suben por la vía única versionada (`SyncRepository`), retirando las llamadas REST sin versión (`RecetasApi.kt`, `ApiDtos.kt`). Los permisos son coherentes (`OWNER`/`ADMIN` en `SyncService.requireEditor`; 403 explicado en `RecetasViewModel.kt:100-110, 845-856` sin bloquear el cursor del pull).
  - No reaparecen ingredientes ni pasos sustituidos ni de recetas borradas (`Daos.kt:57-62, 74-93, 122-141`, `Repositories.kt:891, 996-999, 1324-1339`), y las notas asociadas a una receta cuyo borrado está pendiente conservan su enlace hasta confirmación (`Repositories.kt:904-913, 1089-1109`).
  - Lo editado o borrado tras una subida aceptada con respuesta perdida se conserva frente al 409 gracias a `sent_changes` y a `pushBaseVersionOrNew` (`baseSyncVersion = 0` en altas locales), sin sobrescribir cambios posteriores de otra persona.
  - Los formularios de despensa, notas y compra conservan los cambios ajenos en campos no tocados (`edited`, `asShown`), validan límites del servidor antes de cerrar y no muestran estados falsos de favoritos tras el arreglo de R130/H130.
  - Los residuos de concurrencia inevitables sin cambio de contrato siguen acotados y honestamente declarados en `HANDOFF.md:44-60`.
- **Actualización desde la 1.5.0 (Room 4 → 5) y vuelta atrás:**
  - `MIGRATION_4_5` (`AppContainer.kt:102, 129-133`), `SentChangeEntity` (`Entities.kt:155-156`), `RecetasDatabase` (`RecetasDatabase.kt:18-21, 36`) y `5.json` coinciden exactamente en tabla, columnas, tipos, nulabilidad y clave primaria `(id, resultVersion, content)`, sin modificar ninguna tabla de la versión 4. `UpgradeSyncTest.kt:199-213` valida la migración desde el esquema `4.json` conservando pendientes.
  - Límites declarados y aceptables: lo enviado con respuesta perdida bajo la 1.5.0 no está en `sent_changes`; falta probar sobre una 1.5.0 instalada real y, una vez publicada con Room 5, volver atrás requiere una versión posterior con Room ≥ 5.
- **Privacidad de `sent_changes` y vaciado al cerrar sesión:**
  - `sent_changes` guarda solo `(id, resultVersion, sha256, familyId)` sin texto claro de recetas, notas o despensa. Todas las lecturas y purgas filtran por `familyId` (`Daos.kt:406-432`), se depura en cada descarga (`forgetSettled`) y ante rechazos 4xx (`forget(remembered)` dentro de `NonCancellable` con `acceptsAcks`).
  - Al cerrar sesión, borrar la cuenta, cambiar/restablecer el servidor con sesión abierta o entrar con otra cuenta/servidor, `database.clearAllTables()` vacía también `sent_changes`, protegido por `pendingWipe` y `cacheGeneration` (`RecetasViewModel.kt:241-263, 326-375`, `AppContainer.kt:77`, `Repositories.kt:372-383`).
  - Persisten fuera de este rango los riesgos anteriores de aislamiento ya documentados: **R113** (tarea H prioritaria siguiente) y **R92** (sprint 6.2).
- **Proporcionalidad:**
  - La corrección de esta tarea es una sola condición en producción (`Repositories.kt:948`) acompañada de pruebas dirigidas y combinatorias más profundas, sin tocar servidor, contratos ni esquema adicional. El conjunto de la rama resuelve los fallos del sprint 2.2 con la mínima complejidad necesaria para garantizar que no se pierdan datos familiares.
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` refleja con fidelidad el estado de `101de8a`: la resolución de R130, H130 y R131, el conteo exacto de 403 pruebas, las 29/33 mutaciones, el barrido extra de hasta 6 pasos, el carácter previo de las pruebas de emulador (`02c28a5`), los residuos conocidos, los pendientes anteriores (R113, R112, R121, R92, H91) y las autorizaciones vigentes del 2026-12-23.
  - `docs/roadmap.md` (fuera de `owned_paths`) mantiene los dos textos desactualizados ya anotados en **H91** (`roadmap.md:19, 21`, en especial que despensa y notas ya tampoco cierran sus formularios antes de guardar) y todavía cita la autorización del 2026-12-22 sin recoger R113, R112, R121 ni la actualización del 2026-12-23; actualizarlo corresponde al commit de cierre.

---

## Qué impide aprobar y qué puede ir a una tarea posterior

- **Impide aprobar:** Nada.
- **Commit de cierre (fuera de `owned_paths`):** actualizar `docs/roadmap.md` (**H91** en líneas 19 y 21, y anotar **R113**, **R112**, **R121**).
- **Tarea H prioritaria tras el sprint 2.2 (antes de publicar la próxima versión de Android):** corregir **R113** (capturar propietario de familia/sesión al abrir formularios de alta de despensa y notas).
- **Tareas posteriores (opcionales / planificadas):** **R112**, avisos de conflicto y **R31/R33** (sprint 2.3); **R121** (cantidades con coma en `StockForm`); **R92** y pendientes al cerrar sesión o cambiar de familia (sprint 6.2); **H140**, **H141**, **H83 punto 2** y **R55/R66** (sin sprint); **iOS** (fuera de ámbito por decisión del usuario).

---

## Validación

- **Ejecutada (inspección en solo lectura sobre `C:/tmp/w22/.superpowers/revision-30/`, sin ejecutar comandos):**
  - Lectura íntegra de `diff-correccion.patch` (`1b40d08..101de8a`, 232 líneas: `Repositories.kt`, `ConcurrentEditSyncTest.kt` y `FavoriteSyncSequencesTest.kt`), `anterior-codex.md`, `anterior-antigravity.md`, `log.txt`, `evidencia.json` (`commit: 101de8a9bb726a345178641abb371e678dd32dc6`, `base_commit: aea0fb2afa9ba433e1673e4e442d965d8375f9cc`, 21 rutas Android en `owned_paths`, `supersedes: ["fix-2026-12-23-cambios-perdidos-altas", "fix-2026-12-23-cambios-perdidos-sync", "fix-2026-12-23-favoritos-cruzados"]`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `212618 ms`), `tests.txt` (suma independiente verificada sobre las 36 clases: **403 pruebas**, 0 omitidas, 0 fallos, 0 errores; +3 en `ConcurrentEditSyncTest` y +5 en `FavoriteSyncSequencesTest` respecto a los 395 previos), `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes) y los hunks de producción y esquema `5.json` de `diff-tarea.patch`.
  - Lectura de las fuentes completas relevantes en `fuentes/`: `Repositories.kt`, `Daos.kt`, `Entities.kt`, `RecetasDatabase.kt`, `AppContainer.kt`, `RecetasApi.kt`, `SessionStore.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `StockScreens.kt`, `NotesScreens.kt`, `ShoppingEditors.kt`, `SyncService.java`, `FavoriteSyncSequencesTest.kt`, `ConcurrentEditSyncTest.kt` (tramo relevante), `UpgradeSyncTest.kt`, `FavoriteAndNoteRepositoryOfflineTest.kt`, `StockRepositoryOfflineTest.kt`, `SyncRepositoryE2eTest.kt`, `HANDOFF.md` y `roadmap.md`.
  - Comprobación analítica de la resolución de R130/H130, de las 4 mutaciones supervivientes y de las condiciones de `looksLikeOurLostMark()` frente a `unmarkedAfterwards` y `forgetUnsentDeletes`.
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación de APK, las 33 mutaciones declaradas ni el barrido extra de 5/6 pasos, Semgrep, TruffleHog, `owasp-compliance-checker` ni el cálculo local del SHA-256 de `evidencia.json` (se toma el indicado en el encargo), por la restricción de solo lectura. No se emite un PASS propio de cumplimiento OWASP.
  - Según declara `HANDOFF.md:40-43, 60`: la prueba en emulador API 33 contra servidor y base de pruebas corresponde a `02c28a5` y no se ha repetido sobre `101de8a`; tampoco se ha probado en móvil real, compilación release ni actualización sobre una 1.5.0 instalada real.
  - iOS queda fuera de ámbito por decisión expresa del usuario.

> **[Agente: Google Antigravity | Modelo: Gemini 4 Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

R130, H130 y R131 quedan resueltos con un cambio mínimo y sin regresiones; solo constan dos reservas menores no bloqueantes (**H140** y **H141**, Baja), por lo que la revisión cierra como **`APROBADA_CON_RESERVAS`**. Queda pendiente la ronda 1 de Codex; con ambas revisiones favorables y la CI en verde, rige la autorización del usuario del 2026-12-23 para subir, abrir PR y fusionar (firmar sigue reservado al usuario).
