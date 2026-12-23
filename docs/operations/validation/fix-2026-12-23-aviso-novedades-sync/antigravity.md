Commit: 0ee8af22d4c46f140222cc9bc5219d3220d2dbe8
Evidencia-SHA256: f9467c6184a380c6b01f4bd987f7e4a560f931768d6082f943f6f89c52343c78
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

[Modelo recomendado: gemini-4-neon xhigh]

Revisión de diseño y riesgo (ronda 2 de 3, solo lectura) de `fix-2026-12-23-aviso-novedades-sync` (`7839dc62d5949b859a548689db4702e594095aea..0ee8af22d4c46f140222cc9bc5219d3220d2dbe8`). Modelo y esfuerzo efectivos coinciden con el mínimo H recomendado en `docs/operations/modelos-multiagente.md` (`gemini-4-neon` `xhigh`).

## Decisión de aprobación

- **Impide aprobar:** Nada (0 bloqueantes, 0 altas, 0 medias). Todos los bloqueantes de la ronda 1 (R37, R38 y R39) están resueltos.
- **Puede ir a una tarea posterior (o al cierre documental):** R40 (ya aplazado) y H42, H43 y H44 (todas de severidad **Baja**).

## Estado de los hallazgos de la ronda 1

| Id | Estado | Comprobación en `0ee8af2` |
|---|---|---|
| **R37** (Alta) | **Resuelto** | `FamilyActivityService.recordActivity` (`FamilyActivityService.java:42-52`) crea la fila si falta, la bloquea con `PESSIMISTIC_WRITE`, toma `Instant.now()` tras el bloqueo y evalúa con esa misma fila si el actor estaba al día. Probado con transacciones concurrentes reales contra PostgreSQL en `FamilyActivityControllerTest.simultaneousChangesLeaveBothMembersWithNews` (`:196-225`). Queda un matiz menor de monotonía de reloj en **H42**. |
| **R38** (Media) | **Resuelto** | Se retiraron `startedAt` y `anyChanged`. `SyncService.push` (`SyncService.java:279,338`) registra en un `EnumSet<FamilySection> changed` únicamente las escrituras reales (`upsertRecipe`, `upsertIngredient`, `upsertStep`, `upsertStockItem`, `upsertFamilyNote`) y solo marca borrados cuando `!entity.isDeleted()`. `upsertRecipePhoto` no toca `changed`, de modo que `touchRecipe` en fotos, ingredientes o pasos ya borrados no puede disparar un falso aviso `RECIPE`. Cubierto por `resendingADeletedRecipeWithItsContentDoesNotLightAnySection` (`FamilyActivityControllerTest.java:177-192`). |
| **R39** (Alta) | **Resuelto** | `FamilyActivityService.publish` (`FamilyActivityService.java:77-83`) aísla `RuntimeException` al publicar tras el commit, registra un `warn` con solo `section` (sin contenido familiar ni credenciales), permite continuar las publicaciones de otras secciones del mismo lote y preserva la confirmación al cliente. Cubierto en unitario por `FamilyActivityServiceTest.aFailedLiveNoticeDoesNotReachTheCaller` (`:77-95`); ver matiz de cobertura de integración en **H44**. |
| **R40** (Media) | **Bien aplazado** | Declarado explícitamente como residuo (`HANDOFF.md:27`): un alta idéntica reenviada sobre una fila viva (`baseSyncVersion == null`) sigue reescribiendo la entidad y volviendo a avisar. Depende de la política preexistente de última escritura sobre filas vivas (`SyncService.java:1113-1120`); no compromete datos ni privacidad y corresponde a una tarea específica de idempotencia. |
| **R41** (Media) | **Resuelto** | `FamilySectionActivityRepository.createIfMissing` (`:20-29`) usa `INSERT ... ON CONFLICT (family_id, section) DO NOTHING` y `UserSectionLastSeenRepository.markSeen` (`:18-28`) usa `INSERT ... ON CONFLICT (user_id, family_id, section) DO UPDATE`. Se elimina la colisión de clave primaria en las primeras escrituras simultáneas (incluyendo `markSeen` desde dos dispositivos) y se retira `UserSectionLastSeenEntity.touch`. |
| **R42** (Baja) | **Resuelto** | Eliminada por completo la comparación con `startedAt` en `SyncService.push`. |
| **H38** (Baja) | **Resuelto** | Misma corrección que R38 y R42 (`EnumSet<FamilySection> changed`). |
| **H39** (Baja) | **Parcialmente resuelto / bien aplazado** | `HANDOFF.md` (`:14-17,27-28`) refleja ya con exactitud el código (borrados repetidos/desconocidos, alta reenviada de algo borrado, regla común en subida y REST, R40 y `copyRecipe`). `docs/roadmap.md:19` sigue mencionando solo «las recetas» (fuera de `owned_paths`, recogido en **H43**). |
| **H40** (Baja) | **Resuelto** | El bloqueo en `recordActivity` cierra la carrera y elimina las consultas redundantes a ambos repositorios (pasa a `createIfMissing` + `findLocked` + `lastSeenAt` + `markSeen` opcional). |
| **H41** (Baja) | **Resuelto en lo sustancial** | Añadidas las pruebas de integración de dos editores con novedades pendientes (`FamilyActivityControllerTest.java:148-157`), subida rechazada con 409 (`:160-173`) y el caso `Optional.empty()` en `FamilyActivityServiceTest.java:41-55`. Quedan huecos menores de cobertura recogidos en **H44**. |

## Evaluación por ámbito

1. **Qué avisos ve cada persona de la familia (con red, sin red y en segundo plano):**
   - **Resto de la familia:** crear, editar o borrar recetas, ingredientes, pasos (`RECIPE`), despensa (`STOCK`) o notas (`NOTE`) por `POST /sync/push` enciende una sola vez el aviso de cada sección realmente modificada y publica la señal en vivo tras confirmar la transacción, igual que REST. Si el envío falla (`400`/`403`/`409`) o el lote solo contiene borrados repetidos/desconocidos, altas reenviadas de algo ya borrado o entidades sin aviso (compra, menús, favoritos, fotos), no se enciende ningún aviso.
   - **Quien sube o edita estando al día:** su `last_seen_at` avanza al mismo instante que `last_activity_at`, por lo que `GET /api/v1/families/{familyId}/activity` sigue devolviendo `false`.
   - **Quien sube en segundo plano (o edita por REST) con novedades ajenas sin ver:** `recordActivity` comprueba `activity.getLastActivityAt().isAfter(lastSeenAt)` con la fila bloqueada y **no** avanza su `last_seen_at`; ambos miembros conservan el aviso del cambio del otro.
   - **Dos cambios simultáneos (REST y `push`, o dos REST, incluso los primeros de la familia):** `createIfMissing` + `findLockedByFamilyIdAndSection` serializan ambas anotaciones sin abortar por clave primaria; el segundo ve el cambio del primero, no se marca visto y ambos conservan el aviso (con el caso límite de reloj anotado en **H42**).
   - **Orden de bloqueos:** verificado en los cuatro llamadores incluidos (`SyncService.push:338`, `RecipeService.java:95,119,134`, `StockItemService.java:67,95,105`, `FamilyNoteService.java:77,94,105`): `recordActivity` es siempre el último bloqueo y `SyncService.push` recorre `EnumSet<FamilySection>` en orden determinista mientras REST bloquea a lo sumo una sección y `markSeen` solo toca `user_section_last_seen`, sin inversión de bloqueos entre ellos.
2. **Avisos que sobran, faltan o confunden:**
   - **Anterior a este cambio, ahora también visible en `/sync/push`:** el ping en vivo llega también al propio autor (`RecetasViewModel.kt:1250-1252`, `MainWindow.java:188-189`), encendiendo el punto local si la app está abierta al subir en segundo plano hasta que abra la pestaña o refresque `GET /activity`. Queda fuera de esta tarea y asignado al sprint 2.3 (`docs/roadmap.md:18`).
   - **Anterior a este cambio, aplazado (R40):** el reenvío de un alta idéntica sobre una fila viva tras perderse la respuesta vuelve a avisar.
   - **Anterior a este cambio, fuera de esta tarea:** `RecipeService.copyRecipe` (`RecipeService.java:138-206`) no llama a `recordActivity` en la familia destino.
   - **Fallo del canal en vivo:** si falla la publicación STOMP tras el commit, la subida se confirma igualmente al cliente y el resto de la familia recupera el aviso al consultar `GET /activity`.
3. **Efecto en las aplicaciones publicadas (1.4.1 y 1.5.0):**
   - Sin cambios de contrato HTTP, DTO, STOMP ni esquema de base de datos; compatibilidad total.
   - Beneficio inmediato: lo subido sin red desde 1.4.1 y 1.5.0 pasa a avisar al resto de la familia, las ediciones REST o en segundo plano dejan de tapar novedades ajenas, desaparece el riesgo de fallo 500 por colisión inicial de PK o error del publicador STOMP.
   - Efecto colateral aceptable hasta el sprint 2.3: en 1.4.1 y 1.5.0 con la app abierta en primer plano, una subida en segundo plano mostrará temporalmente el punto en vivo al propio autor, igual que ya ocurre al guardar por REST.
4. **Privacidad entre familias:**
   - Sin regresiones. `SyncService.push` exige rol `OWNER`/`ADMIN` activo en `familyId` (`requireEditor`) antes de bloquear o escribir; todas las consultas de sincronización y actividad están acotadas por `familyId` (y `userId` en `user_section_last_seen`). Borrar un ID de otra familia no escribe ni enciende avisos. El `log.warn` añadido en `FamilyActivityService.java:81` solo registra `section` y la excepción, sin títulos, notas ni credenciales.
5. **Despliegue y vuelta atrás:**
   - Riesgo bajo: 5 archivos de producción en `backend/`, sin migraciones Flyway, sin dependencias nuevas y con SQL nativo estándar de PostgreSQL ya probado contra la base de pruebas.
   - Al fusionar en `main` (cubierto por la autorización del usuario del 2026-12-22) se despliega automáticamente en producción; comprobar después `/api/v1/health`.
   - **Vuelta atrás:** basta revertir el merge commit en `main` (o redesplegar `7839dc6`). No requiere intervención en base de datos ni deja filas sentinela `EPOCH` (solo existen dentro de la transacción antes de `activity.touch(now)`).
6. **Proporcionalidad:**
   - Muy proporcionada: la ronda 2 simplifica la lógica de `SyncService.push` respecto a la ronda 1 y resuelve la concurrencia y el aislamiento de fallos en ~30 líneas limpias sin sobrediseño.
7. **Coherencia con `HANDOFF.md` y `docs/roadmap.md`:**
   - `HANDOFF.md` coincide con el código, las pruebas, los residuos y las limitaciones declaradas.
   - `docs/roadmap.md:19` sigue describiendo el sprint 2.4 solo para recetas y aún no referencia R40 (ver **H43**).

## Hallazgos

### H42 · Severidad: Baja · Introducido por este cambio (interactúa con reloj de pared anterior)
- **Ubicación:** `backend/src/main/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityService.java:46-52`, `backend/src/main/java/org/gipsybuho/recetasfamiliares/activity/UserSectionLastSeenRepository.java:20-23`.
- **Escenario concreto:**
  1. Tras bloquear `family_section_activity`, `recordActivity` toma `now = Instant.now()` y ejecuta `activity.touch(now)` sin asegurar que `now` sea estrictamente posterior a `activity.getLastActivityAt()` a precisión de microsegundos (`TIMESTAMPTZ` en PostgreSQL). Si el reloj del servidor retrocede por un ajuste NTP por salto o si dos transacciones consecutivas caen en el mismo microsegundo, `last_activity_at` queda `<=` al `last_seen_at` que acaba de guardar el primer editor, que dejaría de ver el cambio del segundo (o, en un retroceso, también otros miembros que hubieran mirado entre medias).
  2. `UserSectionLastSeenRepository.markSeen` usa `DO UPDATE SET last_seen_at = EXCLUDED.last_seen_at`, sin impedir retrocesos si un `POST .../seen` concurrente desde otro dispositivo (con marca de tiempo anterior) se ejecuta después del `markSeen` de `recordActivity`.
- **Propuesta mínima:** En `recordActivity`, garantizar monotonía respecto a la fila bloqueada (`Instant previous = activity.getLastActivityAt(); Instant now = Instant.now(); if (!now.isAfter(previous)) { now = previous.plus(1, ChronoUnit.MICROS); }`). En `UserSectionLastSeenRepository.markSeen`, usar `DO UPDATE SET last_seen_at = GREATEST(user_section_last_seen.last_seen_at, EXCLUDED.last_seen_at)`.
- **Destino:** No impide aprobar (probabilidad muy baja en Linux con NTP en modo slew y roundtrips > 1 µs, sin impacto en datos ni privacidad). Puede ir a una tarea posterior (p. ej. sprint 2.3).

### H43 · Severidad: Baja · Documentación fuera de `owned_paths` (pendiente parcial de H39)
- **Ubicación:** `docs/roadmap.md:19` y notas (`docs/roadmap.md:32-47`).
- **Escenario concreto:** La fila del sprint 2.4 sigue describiendo el alcance únicamente como «las recetas subidas por la sincronización», mientras que el código desplegable cubre también despensa (`STOCK`), notas (`NOTE`) y la conservación de novedades ajenas en `recordActivity` (incluyendo REST). Tampoco consta aún el residuo aplazado R40 en las notas del roadmap (sí figura en `HANDOFF.md:27`).
- **Propuesta mínima:** Al actualizar `docs/roadmap.md` tras cerrar el sprint 2.4, reflejar el alcance real (recetas, despensa, notas y conservación de novedades ajenas) y anotar R40 en las notas.
- **Destino:** No impide aprobar (`docs/roadmap.md` no está en `owned_paths` de esta tarea).

### H44 · Severidad: Baja · Introducido por este cambio (cobertura de pruebas)
- **Ubicación:** `backend/src/test/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityControllerTest.java:104-128`, `backend/src/test/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityServiceTest.java:77-95` (en relación con `SyncService.java:500-502,666-668,996-998`).
- **Escenario concreto:**
  1. `FamilyActivityControllerTest.pushingChangesLightsOnlyTheirSectionForTheOthers` verifica el borrado por `/sync/push` de recetas e ingredientes, pero no ejercita en integración el borrado (ni el borrado repetido) de pasos (`SyncService.java:500-502`), despensa (`:666-668`) ni notas (`:996-998`).
  2. La tolerancia a fallos del publicador en vivo (R39) se comprueba en `FamilyActivityServiceTest` con mocks y `TransactionSynchronizationManager` manual, sin prueba de integración sobre `POST /sync/push` verificando ACK, `syncVersion` persistida y actividad cuando el publicador falla tras el commit real.
- **Propuesta mínima:** Añadir en `FamilyActivityControllerTest` el borrado (y borrado repetido) de paso, despensa y nota por `/sync/push`, y un test con `FamilyActivityRealtimePublisher` simulado fallando en una transacción real de `push`.
- **Destino:** No impide aprobar (las ramas de borrado son estructuralmente idénticas a las de receta/ingrediente ya probadas y el `try/catch` en `afterCommit` está verificado por inspección y prueba unitaria). Puede añadirse en una tarea posterior (p. ej. sprint 2.3).

## Validación ejecutada y no ejecutada

- **Comprobado (solo lectura sobre los artefactos de `.superpowers/revision-18/`):**
  - Revisión íntegra de `diff-tarea.patch`, `diff-ronda2.patch`, `ronda1-codex.md`, `ronda1-antigravity.md`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt` y las 21 fuentes suministradas en `fuentes/`.
  - `evidencia.json` liga el commit `0ee8af22d4c46f140222cc9bc5219d3220d2dbe8`, la base `7839dc62d5949b859a548689db4702e594095aea` y las 8 rutas de `owned_paths` con `mvn -B -f backend/pom.xml test` (`exit_code: 0`).
  - Recuento comprobado de `tests.txt` sobre las 41 clases: **294 pruebas, 0 omitidas, 0 fallos y 0 errores** (10 en `FamilyActivityControllerTest`, 5 en `FamilyActivityServiceTest`, 2 en `SyncServiceTest`).
  - `scan.txt`: Semgrep 0 hallazgos (5 packs locales); TruffleHog 3 hallazgos no verificados correspondientes a los falsos positivos conocidos `example.test` fuera del backend modificado.
- **No ejecutado:**
  - Ningún comando, compilación, prueba ni escaneo local por restricción de solo lectura de esta revisión.
  - No he corroborado de forma independiente los trece errores mutados comunicados por el implementador (no figuran sus diffs individuales en los artefactos).
  - No se ha repetido la prueba manual en emulador con los cambios de la ronda 2, ni se han probado las aplicaciones publicadas 1.4.1 y 1.5.0 contra este servidor.
  - Verificación de `/api/v1/health` en producción (pendiente tras fusionar y desplegar).
  - iOS (fuera de ámbito por decisión del usuario).
  - No he inspeccionado otros posibles llamadores fuera de los archivos entregados (p. ej. `V20__create_family_activity_schema.sql` o controladores auxiliares de ingredientes/pasos).

## Revisiones pendientes

- Codex (ronda 2 de `fix-2026-12-23-aviso-novedades-sync`, ámbito técnico/persistencia/concurrencia). Por parte de Google Antigravity, ninguna pendiente en esta ronda.
