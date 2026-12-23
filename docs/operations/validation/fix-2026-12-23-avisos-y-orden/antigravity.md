Commit: 6160e48fdce952b9970bdb041d9e7a8e81eb9681
Evidencia-SHA256: f1dbe6a3eeb0e6a6cd5924de2cde2684b27f6080d0e108a0e8f026473e06cecc
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión de diseño y riesgo (ronda 1 de 3, solo lectura) de `fix-2026-12-23-avisos-y-orden` (`742a6c292b14f57c040bb109984bbceb89964a76..6160e48fdce952b9970bdb041d9e7a8e81eb9681`). Modelo y esfuerzo efectivos cumplen el mínimo H de `docs/operations/modelos-multiagente.md` (`gemini-4-neon` `xhigh`).

## Decisión de aprobación

- **Impide aprobar:** Nada (0 bloqueantes, 0 altas, 0 medias). El diseño es limpio, proporcionado, compatible con las aplicaciones instaladas y reversible sin tocar datos.
- **Puede ir a una tarea posterior:** **H160** (cobertura de pruebas sobre `markLatestSeen` y fotos en el servidor), **H161** (orden en `copyRecipe` ante posiciones empatadas, anterior a este cambio) y **H162** (matices menores en `HANDOFF.md` y `docs/roadmap.md`), todas de severidad **Baja**.

## Evaluación por ámbito

1. **Qué avisos ve cada persona, también con dos dispositivos:**
   - **Cambio propio:** `FamilyActivityService.recordActivity` (`FamilyActivityService.java:40-58`) sigue marcando al autor al día solo si no tenía novedades ajenas pendientes, y ahora envía `actorUserId` en el ping STOMP. Android (`RecetasViewModel.kt:1262-1265`) y escritorio (`ChatRepository.java:150-156`) descartan el ping cuando `actorUserId` coincide con el usuario de la sesión, de modo que un cambio propio ya no enciende el punto ni en el dispositivo desde el que se guarda ni en un segundo dispositivo de la misma persona (coherente con `GET /activity`, que evalúa por usuario).
   - **Cambio propio con novedades ajenas pendientes:** el servidor conserva la marca anterior del autor (`FamilyActivityService.java:54-56`); ignorar el ping propio no borra el aviso local si ya estaba encendido, y `GET /activity` sigue devolviendo `true`. (Si un dispositivo perdió el ping ajeno mientras estaba sin red y no ha vuelto a consultar `GET /activity`, el aviso no reaparece hasta la siguiente consulta; es limitación anterior del canal en vivo, no introducida aquí.)
   - **Mirar mientras otra persona guarda (R43):** `markSeen` pasa a `UserSectionLastSeenRepository.markLatestSeen` (`UserSectionLastSeenRepository.java:35-47`), que copia `last_activity_at` desde `family_section_activity` en una sola sentencia. En PostgreSQL `READ COMMITTED`, el `SELECT` no lee escrituras sin confirmar ni bloquea la fila de actividad (evitando interbloqueos con `recordActivity`): si no había actividad confirmada no inserta nada, y si había una anterior marca solo hasta esa. Lo que se confirma después queda estrictamente posterior y sigue avisando.
   - **Monotonía temporal (H42):** `recordActivity` trunca `Instant.now()` a microsegundos (resolución de `TIMESTAMPTZ` en PostgreSQL) y avanza al menos `+1 µs` sobre `activity.getLastActivityAt()` (`FamilyActivityService.java:48-51`), impidiendo que un retroceso de reloj o un empate en el mismo microsegundo oculten un cambio.
   - **Dos dispositivos de la misma persona (R44):** tanto `markSeen` como `markLatestSeen` actualizan con `GREATEST(user_section_last_seen.last_seen_at, EXCLUDED.last_seen_at)` (`UserSectionLastSeenRepository.java:22-23,41-42`), así que una petición más lenta de un segundo dispositivo no puede hacer retroceder lo ya visto. Si un dispositivo mira una sección mientras el otro abre la misma pestaña, el punto local del segundo solo se limpia al visitarla o recargar (comportamiento anterior por diseño, al no existir evento en vivo de «visto»).
   - **Bloqueos y cobertura R45/H44:** el orden de bloqueos no cambia (`markLatestSeen` no toma bloqueo de fila sobre `family_section_activity`). Se incorporan las pruebas pedidas en el 2.4: concurrencia real entre `POST /sync/push` (OWNER) y `PUT /recipes/{id}` (ADMIN) (`FamilyActivityControllerTest.java:287-327`), borrados y reborrados de paso, despensa y nota (`:145-174`), y fallo del publicador STOMP sin estropear el `push` (`:177-189`).

2. **Qué dato nuevo viaja y si es proporcionado:**
   - Solo se añade `actorUserId` (UUID interno del usuario autor) a `FamilyActivityPing` (`FamilyActivityPing.java:4`, `FamilyActivityRealtimePublisher.java:24`) en `/topic/families/{familyId}/activity`.
   - **Privacidad y proporcionalidad:** el topic está restringido a miembros activos de esa familia (con corte de WebSocket al expulsar), que ya conocen los `userId` de la familia en `/members`, `/presence`, recetas, rankings y chat. No viaja contenido de recetas, despensa ni notas, ni correos ni nombres; el `log.warn` de error de publicación (`FamilyActivityService.java:85`) tampoco añade `actorUserId`. Frente a la alternativa de emitir por `/user/.../queue/activity` con fan-out por miembro (que además rompería compatibilidad con clientes ya instalados), añadir `actorUserId` al ping familiar es mínimo y proporcionado.

3. **Desplegar el servidor antes que las aplicaciones y poder volver atrás:**
   - **Servidor nuevo con apps instaladas (1.4.1 y 1.5.0):** las versiones actuales deserializan con Gson, que ignora campos JSON desconocidos (`actorUserId`); conservan su comportamiento actual frente a avisos propios y se benefician desde el primer momento de R43, R44, H42 y del orden determinista del servidor (en escritorio, de inmediato). `POST /{section}/seen` mantiene el contrato `204 No Content`.
   - **Apps nuevas con servidor anterior (o tras vuelta atrás):** `actorUserId` llega `null` tanto en Android (`ApiDtos.kt:589`) como en escritorio (`FamilyDtos.java:49`); ambos comprueban `!= null` antes de comparar y se comportan como antes, verificado en `RecetasViewModelTest.kt:271` y `ChatRepositoryActivityTest.java:33`.
   - **Vuelta atrás:** no hay migración Flyway ni cambios en Room ni nuevos valores persistidos incompatibles. Una vez en marcha el servidor nuevo, `last_seen_at <= last_activity_at` sigue siendo plenamente válido para `isUnseen` en el servidor anterior (`lastActivityAt.isAfter(lastSeenAt)`). Basta desplegar la versión anterior del servidor.

4. **Si el orden fijo `(position, id)` basta o confunde:**
   - **Basta para el sprint 2.3a:** cierra el problema real de R31 —duplicados u omisiones al paginar `GET /shopping-lists/{id}/items` (`ShoppingListService.java:180`), discrepancias entre PostgreSQL y Room (`Daos.kt:50,54,105,109,228,358,366`) y elección determinista de portada coherente con `findCoverCandidates` y `observeCovers`. Como los identificadores son UUID v4 en minúsculas con guiones en posiciones fijas (`[0-9a-f-]`), el orden `BINARY` de SQLite coincide con las colaciones habituales de PostgreSQL.
   - **No renumerar es acertado:** renumerar posiciones en `SyncService.push` mutaría filas ajenas y provocaría conflictos 409 innecesarios en otros dispositivos offline.
   - **Matices de UX asumibles:** si dos personas añaden un paso a la vez en la misma posición, ambos quedan con ese mismo `position` hasta la siguiente edición/guardado de la receta y el desempate entre ellos sigue el UUID (orden estable pero arbitrario respecto al reloj). En ingredientes, compra y fotos es inocuo; en pasos de receta puede resultar llamativo si la vista muestra `step.position` en lugar del índice visual (no verificable sin leer las pantallas de UI), y al copiar una receta con empates a otra familia puede invertirse el orden relativo de las filas empatadas (**H161**). Nada de esto justifica complicar el 2.3a.

5. **Coherencia de `HANDOFF.md` y `docs/roadmap.md` con el código:**
   - `HANDOFF.md` refleja fielmente lo implementado, la ausencia de migraciones, los recuentos de pruebas de `tests.txt` y las limitaciones declaradas.
   - `docs/roadmap.md` ya recoge el alcance real del 2.4 (`:20`, cerrando H43), los residuos R40 y `copyRecipe` (`:49-50`) y las pruebas R45/H44 en 2.3a (`:48`). Solo quedan dos detalles menores de redacción anotados en **H162**.

## Hallazgos

### H160 · Severidad: Baja · Introducido por este cambio (cobertura de pruebas)
- **Ubicación:** `backend/src/test/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityControllerTest.java:273-284`, `backend/src/test/java/org/gipsybuho/recetasfamiliares/sync/SyncControllerTest.java:1357-1377` (en relación con `backend/src/main/java/org/gipsybuho/recetasfamiliares/activity/UserSectionLastSeenRepository.java:35-47` y `backend/src/main/java/org/gipsybuho/recetasfamiliares/photos/RecipePhotoService.java:44-46`).
- **Escenario concreto:**
  1. `aLateVisitDoesNotUndoANewerOne` comprueba el `GREATEST` de `lastSeenRepository.markSeen(...)`, pero no ejercita `lastSeenRepository.markLatestSeen(...)` (la consulta que realmente ejecuta `POST /{section}/seen` cuando dos dispositivos del mismo usuario visitan una sección, R44). Una regresión que quitara `GREATEST` en `markLatestSeen` no haría fallar ninguna prueba.
  2. `contentInTheSamePositionHasAFixedOrder` comprueba el desempate por `id` en ingredientes, pasos y productos paginados de la compra, pero no incluye `GET /recipes/{recipeId}/photos` (sí probado en Android en `SyncRepositoryRoomTest.kt:99-100`) ni el parámetro `includeDeleted=true`.
- **Propuesta mínima:** En `aLateVisitDoesNotUndoANewerOne`, comprobar también que llamar a `familyActivityService.markSeen(...)` cuando `last_seen_at` es posterior a `last_activity_at` conserva la marca más reciente; y añadir fotos con posición empatada en `contentInTheSamePositionHasAFixedOrder`.
- **Destino:** Tarea posterior. No impide aprobar: tanto `GREATEST` en `markLatestSeen` como los métodos `OrderByPositionAscIdAsc` en `RecipePhotoRepository` están verificados por inspección.

### H161 · Severidad: Baja · Anterior a este cambio (visible en el diff)
- **Ubicación:** `backend/src/main/java/org/gipsybuho/recetasfamiliares/recipes/RecipeService.java:160-195`.
- **Escenario concreto:** `copyRecipe` lee ingredientes, pasos y fotos en orden fijo (`OrderByPositionAscIdAsc`), pero crea las filas copiadas conservando `getPosition()` sin renumerar y generando nuevos UUID aleatorios. Si la receta origen tenía dos pasos, ingredientes o fotos compartiendo `position` (por altas simultáneas sin renumerar), la copia en la familia destino mantiene ese empate con UUID nuevos y tiene un 50 % de probabilidad de invertir su orden respecto al origen (o de elegir otra foto como portada si el empate era en la primera posición).
- **Propuesta mínima:** Al copiar a otra familia (donde las filas nuevas aún no existen en ningún cliente offline y no pueden generar conflictos 409), asignar posiciones consecutivas `1..N` siguiendo el orden `OrderByPositionAscIdAsc` leído del origen.
- **Destino:** Tarea posterior (escenario muy poco frecuente y anterior a esta tarea). No impide aprobar.

### H162 · Severidad: Baja · Documentación (anterior a este cambio y resumen de alcance)
- **Ubicación:** `HANDOFF.md:39`, `docs/roadmap.md:17`.
- **Escenario concreto:**
  1. En `HANDOFF.md:39` (residuo heredado del 2.2), el aviso cuando un conflicto descarta un cambio propio sigue referido a `(sprint 2.3)`, cuando `docs/roadmap.md:17-19` ya partió el 2.3 en `2.3a`, `2.3b` y `2.3c` (ese aviso corresponde al `2.3b`).
  2. En `docs/roadmap.md:17`, la fila del `2.3a` resume R31 como «pasos o ingredientes», aunque el cambio incluye también productos de la lista de la compra (y su paginación) y fotos de recetas, tal como recoge con precisión `HANDOFF.md:19-20`.
- **Propuesta mínima:** Corregir `(sprint 2.3)` a `(sprint 2.3b)` en el próximo relevo de `HANDOFF.md` y, al actualizar `docs/roadmap.md`, ampliar la mención de R31 en la fila 2.3a a productos y fotos.
- **Destino:** Cierre documental / tarea posterior. No impide aprobar.

## Validación ejecutada y no ejecutada

- **Comprobado (solo lectura sobre los artefactos de `.superpowers/revision-22/`):**
  - Revisión íntegra de `diff-tarea.patch`, `anterior-codex.md`, `anterior-antigravity.md`, `log.txt`, `tests.txt`, `scan.txt`, `evidencia.json` y las 32 fuentes entregadas en `fuentes/`.
  - `evidencia.json` liga el commit `6160e48fdce952b9970bdb041d9e7a8e81eb9681`, la base `742a6c292b14f57c040bb109984bbceb89964a76` y las 27 rutas de `owned_paths` con los tres perfiles (`backend`, `desktop`, `android`), todos con `exit_code: 0`.
  - Recuento verificado clase por clase en `tests.txt`: **servidor 301 pruebas** (41 clases, 0 omitidas, 0 fallos/errores), **escritorio 178 pruebas** (27 clases, 1 omitida en `TokenVaultTest`, 0 fallos/errores) y **Android 415 pruebas** (38 clases, 0 omitidas, 0 fallos/errores).
  - `scan.txt`: Semgrep 0 hallazgos bloqueantes (5 packs locales); TruffleHog 3 hallazgos no verificados, todos sobre la URI de ejemplo `example.test` fuera del cambio.
- **No ejecutado:**
  - Ningún comando, compilación, prueba, escaneo ni cálculo de SHA-256 de `evidencia.json` por restricción de solo lectura de esta revisión.
  - No se ha verificado independientemente el APK de depuración ni los 19 fallos mutados comunicados (no figuran sus diffs ni salidas en los artefactos; además se ejecutaron antes de unir con la PR #48).
  - No se han inspeccionado archivos fuera de `.superpowers/revision-22/` —en particular, los repositorios/cachés locales de recetas, compra y fotos del escritorio (por lo que «El escritorio enseña el orden que le da el servidor» en `HANDOFF.md:20` no se ha comprobado directamente en código) ni las pantallas de UI que pintan los pasos de receta.
  - No probado en emulador, en un móvil real ni con las aplicaciones instaladas (1.4.1 / 1.5.0) contra el servidor nuevo.
  - iOS (fuera de ámbito por decisión del usuario).

## Revisiones pendientes

- Codex (ronda 1 de `fix-2026-12-23-avisos-y-orden`). Por parte de Google Antigravity, ninguna pendiente en esta ronda.
