Commit: c2ba0f182bea0143eae215a375e07585b655f959
Evidencia-SHA256: eef4aa53c070f99d1e58c584104388cf385596a36cf477587a85c42a94bbb832
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión independiente de diseño y riesgo (ronda 3 de 3) de `fix-2026-12-23-cambios-descartados` (`889fca97f1bd0f9e3472a4ec5a9b356ab9fb8758..c2ba0f182bea0143eae215a375e07585b655f959`; cambios de esta ronda en `diff-correccion.patch` desde `abc9da67`; sprint 2.3b, solo Android, migración Room 5→6, sin cambios de servidor ni de contrato). Revisión en solo lectura, sin modificar archivos, ejecutar comandos ni lanzar subagentes.

**Nada impide aprobar.** La corrección de la ronda 3 cierra **H181** (Antigravity) y los bloqueantes **R190** y **R191** más **R194** (Codex) con un diseño acotado y limpio (`DownloadNotices` ligado a una sola descarga), sin introducir hallazgos nuevos ni regresiones de aislamiento familiar, sesión, persistencia o UI. Se mantiene el veredicto **`APROBADA_CON_RESERVAS`** únicamente por las reservas no bloqueantes ya conocidas y documentadas de rondas anteriores (**H180**, **H182**, **R192**, **R185** y los residuos menores de `HANDOFF.md:29-36`, además de no haberse probado en móvil real ni en actualización real desde la 1.5.0).

---

## Verificación de la corrección de ronda 3 (`abc9da67..c2ba0f18`)

| ID ronda 2 | Estado en `c2ba0f18` | Verificación en el código y pruebas |
|---|---|---|
| **H181** (Baja, Antigravity) | **Resuelto** | `applyPullPage` (`android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/repository/Repositories.kt:978`) exige `it.change == DiscardedChange.EDIT && it in noticed` antes de promocionar un aviso previo de receta a `EDIT_OF_DELETED`. Un borrado posterior en otra descarga ya no altera ni reactiva un aviso `EDIT` aplazado. Probado para borrado propio y ajeno en `DiscardedChangeTest.kt:405-427`. |
| **R190** (Alta, Codex) | **Resuelto** | Se elimina el conjunto `restored` por id de padre y se sustituye por `DownloadNotices.content` (`Repositories.kt:220-236, 274-281, 949, 1018, 1126, 1143-1146`), que guarda las filas `SyncRow` exactas que estaban pendientes al avisar de la receta o de la lista restaurada. `mergePulled` solo omite el aviso si `local in alreadyCounted`; cualquier edición entre páginas cambia el contenido y `updatedAt`, deja de coincidir y se avisa. Probado con y sin cambio previo para recetas y listas (`DiscardedChangeTest.kt:359-385`), con pasos (`316-336`) y sin afectar a otras recetas (`387-402`). |
| **R191** (Alta, Codex) | **Resuelto** | `applyPulledShopping` (`Repositories.kt:1129-1139`) filtra los avisos `EDIT_OF_DELETED` de productos por `it in noticed` (solo `occurrence` creadas en esta misma descarga), de modo que un borrado posterior de la lista —propio o ajeno— no borra avisos aplazados de descargas anteriores. Probado en `DiscardedChangeTest.kt:405-427`. |
| **R194** (Baja, Codex) | **Resuelto** | `DiscardedChangeTest.kt:464-466` verifica en la cadena de causas de la excepción que el fallo procede del disparador SQLite (`"lleno"`). |
| **H180** / **R193** (Baja) | **Aplazado y documentado** | Sin cambios en `DiscardedChangesDialog.kt`. Documentado en `HANDOFF.md:14, 31-32` (giro de pantalla previsto en sprint 3.1; sin recuento con muchos avisos). |
| **H182** (Baja) | **Previsto en commit de cierre** | `docs/roadmap.md:21` sigue fuera de `owned_paths` y pendiente de actualizar en el commit de cierre. |
| **R192** (Media, Codex) | **Aplazado y documentado** | Renumeración al quitar el primer ingrediente o paso antes de un borrado remoto; documentado en `HANDOFF.md:29-30`. |

### Análisis de si la corrección introduce algo nuevo

- **Agrupación en la misma página vs. varias páginas:** en recetas, si la receta restaurada (`DELETE`) y un ingrediente pendiente llegan en la misma página, `notices.putIfAbsent` (`Repositories.kt:941`) preserva `DELETE` antes de `changedInside` (`984-985`); si llegan en páginas distintas, `noticed.content` (`1018`) suprime solo las filas intactas desde la página 1. En listas de la compra, `deletedHere` (`1115-1116`, leído antes de `listDao.upsertAll`) cubre la misma página y `noticed.content` (`1126, 1145`) las páginas posteriores.
- **Ediciones dentro de una receta ya avisada como `EDIT`:** `Repositories.kt:1018` incorpora a `noticed.content` los ingredientes y pasos pendientes de cualquier receta presente en `notices` (no solo `DELETE`). Esto evita generar una segunda `occurrence` idéntica de `Receta «…»: tu cambio no se ha guardado` cuando título y contenido se reparten entre dos páginas, manteniendo el aviso si la persona edita la fila entre páginas o si luego llega el borrado de la receta (`976-978`). No supone pérdida silenciosa adicional: el aviso ya indica el descarte sobre la receta completa.
- **Segundo `pullOnce` en `recoverFromConflict` (`Repositories.kt:914-923`):** `DownloadNotices` es local a cada `pullOnce`; si tras un 409 la descarga desde el cursor no explicase el conflicto y se repitiese desde `from = null`, la segunda descarga empezaría con un `DownloadNotices` limpio. Solo podría aparecer un aviso extra en un escenario extremo (recaída a `from = null` por reloj/cursor combinado con un cambio en vuelo no incluido en `sent` o fila heredada sin base y padre/hijo partidos por el cursor), nunca una pérdida silenciosa. No justifica más complejidad.
- **Aislamiento familiar y de sesión:** `DownloadNotices` no sobrevive fuera de una llamada `pullOnce(familyId, session, …)`, no toca persistencia ni UI, y `applyPullPage` / `applyPulledShopping` siguen filtrando por `familyId` y validando `isCurrent(session)` dentro de la transacción.

---

## Hallazgos nuevos (desde H183)

**Ninguno.** La corrección de `c2ba0f18` no introduce nuevos hallazgos.

### Reservas abiertas procedentes de rondas anteriores (no bloqueantes)

| ID | Severidad | Origen | Estado | Impide aprobar |
|---|---|---|---|---|
| **H180** / **R193** | Baja | Ronda 2 (`DiscardedChangesDialog.kt:32, 52-61`) | Aplazado al sprint 3.1 y documentado en `HANDOFF.md:14, 31-32` | No |
| **H182** | Baja | Documentación de coordinación (`docs/roadmap.md:21`, seguimiento de H174) | Previsto en el commit de cierre (fuera de `owned_paths`) | No |
| **R192** | Media | Renumeración anterior a la tarea + interpretación como descarte en 2.3b (`Repositories.kt:249-250, 378-385`) | Aplazado y documentado en `HANDOFF.md:29-30` | No |
| **R185** | Media | Anterior a la tarea (pendientes de 1.4 o anterior sin versión base) | Documentado en `HANDOFF.md:33` | No |

---

## Valoración por criterios de diseño y riesgo

- **Comprensión para la familia y avisos que faltan, sobran o confunden:**
  - Los mensajes (`DiscardedChangesDialog.kt:55, 65-79`) explican con claridad qué pasó y qué hacer, con etiquetas diferenciadas («Lista de la compra» y «Producto de la compra»).
  - Con **R190**, **R191** y **H181** cerrados, ya no desaparecen avisos aplazados al borrarse después la lista o la receta, ni se callan ediciones nuevas hechas entre páginas de una recuperación.
  - Quedan únicamente los residuos acotados y declarados en `HANDOFF.md:29-36` (R192, R185, borrado en página anterior a un alta llegada, corte entre páginas y producto sin nombre de lista —H173—), ninguno de ellos bloqueante para una app familiar.
- **Proporcionalidad del diálogo con «Entendido» y «Más tarde» (muchos avisos y modo cocina):**
  - Sin cambios respecto a ronda 2: adecuado para el uso familiar. «Más tarde» despeja la pantalla al instante mientras se cocina sin borrar de Room; «Entendido» olvida solo el lote mostrado por `occurrence`; con muchos avisos, `verticalScroll` (`DiscardedChangesDialog.kt:54`) mantiene visibles ambos botones. Siguen pendientes de mejora en sprint 3.1 la supervivencia al giro y el recuento cuando haya varios avisos (**H180**).
- **Accesibilidad:**
  - Sin cambios respecto a ronda 2: `DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)`, `Modifier.semantics { heading() }` en el título, ítems en nodos `Text` separados y botones `TextButton` de Material 3 (`DiscardedChangesDialog.kt:51-61`), verificados en `DiscardedChangesDialogTest.kt`.
- **Datos guardados en el teléfono, retención y aislamiento entre familias:**
  - Sin cambios de esquema ni de almacenamiento respecto a ronda 2: `discarded_changes` (`Entities.kt:173-181`, `AppContainer.kt:136-140`, `6.json:799-850`, `identityHash: 2aa60c923ead32189c7f18096cf1e1a6`) guarda solo metadatos mínimos (`id`, `familyId`, `kind`, `name`, `change`, `occurrence`), sin el contenido perdido.
  - Retención: hasta pulsar «Entendido», cerrar sesión (`wipeLocalCaches()` → `clearAllTables()`), borrar la cuenta, cambiar de servidor con sesión abierta o entrar con otra cuenta/servidor.
  - Aislamiento familiar intacto en SQL (`Daos.kt:408-409`), escritura transaccional tras `isCurrent(session)` (`Repositories.kt:938`), memoria de la descarga (`DownloadNotices` acotada a `pullOnce`) y presentación (`DiscardedChangesDialog.kt:33-34`).
- **Vuelta atrás:**
  - Sin cambios de servidor ni de contrato y sin versión de Android publicada tras la 1.5.0 (Room 4): fusionar en `main` no despliega nada y revertir antes de publicar no afecta a la familia. Una vez publicada una versión con Room 6, volver atrás requiere una versión posterior con `versionCode` mayor y esquema ≥ 6 (`HANDOFF.md:58`).
- **Coherencia de `HANDOFF.md` y `docs/roadmap.md`:**
  - `HANDOFF.md` coincide con el comportamiento actual del código, precisa ahora con exactitud cuándo reaparece «Más tarde» (`HANDOFF.md:14, 31-32`) y recoge todos los residuos abiertos (`29-36`). Nota menor sin impacto técnico: `HANDOFF.md:23` dice *"seis de ellos solo después de ampliar las pruebas"* frente a *"tres de estos últimos, solo tras ampliar las pruebas"* en `encargo-antigravity.md:23`; conviene alinear el dato en el commit de cierre.
  - `docs/roadmap.md:21` sigue describiendo R33 y R112 de forma desfasada respecto al código y `HANDOFF.md` (**H182**), previsto ya para el commit de cierre.

---

## Qué impide aprobar y qué pasa a tareas posteriores

- **Impide aprobar:** Nada.
- **Commit de cierre (fuera de `owned_paths`):** actualizar `docs/roadmap.md:21` (**H182**) y alinear si procede el detalle editorial de `HANDOFF.md:23`.
- **Tareas posteriores (aplazables):**
  - **H180** / **R193** en sprint 3.1 (mover `postponed` a `RecetasViewModel` y mostrar recuento cuando `changes.size > 1`).
  - **R192** (evitar aviso falso por renumeración al quitar el primer ingrediente o paso si otra persona borra la receta).
  - Residuos ya documentados en `HANDOFF.md:33-36` (**R185**, nombre de lista en avisos de producto **H173**, borrado en página anterior a alta llegada y corte entre páginas).

---

## Validación

- **Ejecutada (inspección en solo lectura dentro de `C:/tmp/w23b/.superpowers/revision-25/`, sin ejecutar comandos):**
  - Lectura íntegra de `encargo-antigravity.md`, `ronda2-antigravity.md`, `ronda2-codex.md`, `diff-correccion.patch` (311 líneas; solo modifica `Repositories.kt`, `DiscardedChangeTest.kt` y `SyncRepositoryTest.kt`), `log.txt`, `evidencia.json` (commit `c2ba0f182bea0143eae215a375e07585b655f959`, `base_commit: 889fca97f1bd0f9e3472a4ec5a9b356ab9fb8758`, 17 `owned_paths` en `android/`, perfil `android`, `gradle testDebugUnitTest --rerun-tasks`, `exit_code: 0`, `242416 ms`), `tests.txt` (suma independiente comprobada en las 40 clases: **456 pruebas**, 0 omitidas, 0 fallos, 0 errores; +3 pruebas nuevas en `DiscardedChangeTest` respecto a ronda 2) y `scan.txt` (Semgrep 0 hallazgos en 5 packs locales; TruffleHog 3 URI `example.test` no verificadas, 0 bloqueantes).
  - Lectura completa en `fuentes/` de `Repositories.kt`, `DiscardedChangeTest.kt`, `Entities.kt`, `Daos.kt`, `DiscardedChangesDialog.kt`, `DiscardedChangesDialogTest.kt`, `AppContainer.kt`, `RecetasDatabase.kt`, `SyncWorker.kt`, `RecetasViewModel.kt`, `HANDOFF.md` y `roadmap.md`, más los tramos relevantes de `6.json`, `RecetasApp.kt`, `RecipeSaveTest.kt`, `SyncRepositoryTest.kt` y `RecetasViewModelTest.kt`.
- **No ejecutada:**
  - Google Antigravity no ha ejecutado comandos, Gradle, compilación del APK, las pruebas de mutación declaradas en el encargo (59 de ronda 2 + 10 de esta corrección), Semgrep, TruffleHog, `owasp-compliance-checker` (no se emite PASS OWASP automatizado) ni el cálculo local del SHA-256 de `evidencia.json` (se toma el valor facilitado en el encargo), por la restricción de solo lectura.
  - Según consta en el encargo y `HANDOFF.md:23, 57`: no probado en emulador, móvil real, compilación release ni al actualizar desde la 1.5.0 instalada (Room 4→6). iOS queda fuera de ámbito por decisión del usuario.

**Revisiones pendientes:** ronda 3 de Codex sobre `c2ba0f182bea0143eae215a375e07585b655f959` (la ronda 3 de Google Antigravity queda completada con veredicto favorable).

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Cierre de la ronda 3 de Antigravity: **H181**, **R190**, **R191** y **R194** quedan resueltos sin introducir hallazgos nuevos ni regresiones; solo permanecen las reservas menores ya documentadas (**H180**, **H182**, **R192**, **R185** y la validación pendiente en dispositivo real/actualización 1.5.0), por lo que la revisión cierra como **`APROBADA_CON_RESERVAS`**.
