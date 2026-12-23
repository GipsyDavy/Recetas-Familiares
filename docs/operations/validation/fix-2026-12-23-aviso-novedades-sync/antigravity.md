Commit: cf94c8fff459f27c1b461b5db111c81b737fa13d
Evidencia-SHA256: 05c5cd55b26813d9057e1b3b89dfa323952b26e24a540059dcc701e7d5b8f0e1
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Google Antigravity | Modelo: Gemini Neon | Esfuerzo: xhigh | Nivel: H]**

Revisión de diseño y riesgo (ronda 1 de 3, solo lectura) de `fix-2026-12-23-aviso-novedades-sync` (`7839dc62d5949b859a548689db4702e594095aea..cf94c8fff459f27c1b461b5db111c81b737fa13d`). Modelo y esfuerzo efectivos coinciden con el mínimo H recomendado en `docs/operations/modelos-multiagente.md` (`gemini-4-neon` `xhigh`).

## Decisión de aprobación

- **Impide aprobar:** Nada (0 bloqueantes, 0 altas, 0 medias).
- **Puede ir a una tarea posterior (o al cierre documental):** H38, H39, H40 y H41 (todas de severidad **Baja**).

## Evaluación por ámbito

1. **Qué ve cada persona (con red, sin red y en segundo plano con novedades ajenas):**
   - **Resto de la familia:** crear, editar o borrar recetas, ingredientes, pasos (`RECIPE`), despensa (`STOCK`) o notas (`NOTE`) mediante `POST /sync/push` ahora actualiza `family_section_activity` una sola vez por sección afectada y publica el ping tras el commit (`publishAfterCommit`), igual que REST. Borrar filas desconocidas, reenviar un alta de algo ya borrado o subir solo compra, menús, favoritos o fotos no enciende ningún aviso.
   - **Quien sube estando al día (`actorUpToDate == true`):** su `last_seen_at` avanza al mismo `now` que `last_activity_at`, por lo que `GET /api/v1/families/{familyId}/activity` sigue devolviendo `false` para esa persona. En vivo sigue recibiendo su propio ping WebSocket (`handleActivityPing` en `RecetasViewModel.kt` y `setActivityListener` en `MainWindow.java`), limitación anterior a este cambio ya asignada al sprint 2.3.
   - **Quien sube con novedades ajenas sin ver (`actorUpToDate == false`):** `FamilyActivityService.recordActivity` ya no avanza su `last_seen_at`, ni en `SyncService.push` ni en REST (`RecipeService`, `StockItemService`, `FamilyNoteService`). Subir cambios acumulados en segundo plano al recuperar la red (o guardar por REST mientras otro miembro publicó novedades) ya no borra el aviso pendiente de los demás. En Android (`RecetasViewModel.kt:1254-1260`), donde `markSectionSeen` solo envía el `POST .../seen` si la sección figura en `_sectionsWithUnseenActivity`, esto además evita perder avisos cuando el usuario entra sin haber refrescado aún el estado de actividad.
2. **Avisos que sobran, faltan o confunden:**
   - **Anterior a este cambio, ahora también visible en `/sync/push`:** el ping en vivo al propio autor (sprint 2.3). Cuando `SyncWorker` suba cambios sin red con la app abierta en otra pestaña, el autor verá encenderse el punto de su propia sección aunque `GET /activity` sea `false`, hasta que llegue el sprint 2.3.
   - **Anterior a este cambio, ahora visible en avisos:** un reenvío de un alta **viva** tras perder la respuesta (`baseSyncVersion == null`) reescribe la fila y vuelve a encender el aviso (ver H39).
   - **Anterior a este cambio, fuera de esta tarea:** `RecipeService.copyRecipe` (`RecipeService.java:137-206`) copia una receta a otra familia por REST sin invocar `recordActivity` sobre la familia destino.
3. **Efecto en las aplicaciones publicadas (1.4.1 y 1.5.0):**
   - Sin cambios de contrato HTTP, DTO, WebSocket ni esquema de base de datos; compatibilidad completa.
   - Beneficio inmediato para 1.4.1 y 1.5.0: las subidas sin red de recetas, despensa y notas pasan a avisar al resto de la familia, y las escrituras REST dejan de ocultar novedades ajenas sin ver.
   - Efecto colateral aceptable hasta el sprint 2.3: las subidas sin red con la app abierta en primer plano pueden mostrar el punto en vivo al propio autor, igual que ya ocurría al guardar por REST.
4. **Privacidad entre familias:**
   - Correcta y sin regresiones. `SyncService.push` exige `OWNER`/`ADMIN` de `familyId` (`requireEditor`) antes de bloquear o escribir; todas las consultas de sincronización y actividad (`family_section_activity` y `user_section_last_seen`) están acotadas por `familyId` (y `userId` en `last_seen`), por lo que pertenecer a varias familias no mezcla avisos ni estado visto. Un borrado con `id` de otra familia se ignora sin generar actividad y un fallo/conflicto (`400`/`403`/`409`/PK) revierte la transacción sin disparar `publishAfterCommit`.
5. **Despliegue y vuelta atrás:**
   - Riesgo bajo: solo cambian dos servicios del backend (`FamilyActivityService.java` y `SyncService.java`), sin migraciones Flyway ni dependencias nuevas.
   - Al fusionar en `main` se despliega en producción; verificar después `/api/v1/health`.
   - **Vuelta atrás:** revertir el commit en `main` (o redesplegar `7839dc6`). No requiere pasos sobre base de datos ni deja registros incompatibles en `family_section_activity` o `user_section_last_seen`.
   - El límite conocido de colisión de clave primaria en el primer `INSERT` simultáneo de una familia/persona en una sección ya existía en REST; además, entre dos `SyncService.push` de la misma familia no puede ocurrir porque ambos serializan en `familyRepository.findLockedById(familyId)` (`SyncService.java:274`). Solo puede darse entre un `push` y una escritura REST o `POST .../seen` en esa primera fila, y el cliente reintenta sin pérdida de datos.
6. **Proporcionalidad:**
   - Solución mínima, clara y bien acotada al problema antes de liberar Android 2.1.
7. **Coherencia con `HANDOFF.md` y `docs/roadmap.md`:**
   - Mayoritariamente fiel, con dos imprecisiones menores recogidas en H39.

## Hallazgos

### H38 · Severidad: Baja · Introducido por este cambio (interactúa con lógica anterior)
- **Ubicación:** `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:278`, `334-346`, `364-366` (en interacción con `458`, `500` y `1046`, anteriores al cambio).
- **Escenario concreto:**
  1. `SyncService.push` decide si una sección cambió comparando el `updatedAt` de cada ACK con `startedAt = Instant.now()` (reloj de pared, no monótono). Si un ajuste NTP hace retroceder el reloj durante la transacción, una escritura real puede quedar con `updatedAt < startedAt` y omitir el aviso; a la inversa, una fila no modificada con `updatedAt >= startedAt` (por retroceso de reloj o redondeo de microsegundos en PostgreSQL en un envío casi inmediato) dispararía un aviso falso.
  2. Además, si un lote incluye una receta ya borrada (p. ej. alta reenviada de algo borrado o borrado repetido) junto con un borrado repetido de un ingrediente, paso o foto ya borrados de esa misma receta, `upsertIngredient` (`:458`), `upsertStep` (`:500`) y `upsertRecipePhoto` (`:1046`) invocan incondicionalmente `touchRecipe`, que actualiza `updatedAt` en la entidad gestionada de `pushedRecipes`. Al construir `recipes` en `:334`, `anyChanged(recipes, ...)` devuelve `true` y enciende el aviso de `RECIPE` sin cambio real.
- **Propuesta mínima:** Registrar directamente un `EnumSet<FamilySection>` (o booleanos locales) en el momento en que cada `upsert*` realiza una escritura real, en lugar de inferirlo por comparación de `Instant.now()`.
- **Destino:** No impide aprobar; puede tratarse en una tarea posterior (p. ej. en el sprint 2.3 al tocar el backend de avisos).

### H39 · Severidad: Baja · Parcialmente introducido por este cambio
- **Ubicación:** `HANDOFF.md:15`, `docs/roadmap.md:19` (en relación con `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncService.java:410-438`).
- **Escenario concreto:**
  1. `HANDOFF.md:15` afirma sin matiz que «Un reenvío o un borrado desconocido no avisan». En el código, solo no avisan el reenvío de un alta de algo **ya borrado** (`isResentCreateOfDeleted`) o un borrado desconocido/repetido. Si falla la red al devolver la respuesta de un alta nueva (receta, ingrediente, paso, despensa o nota con `baseSyncVersion == null`) y el cliente reenvía ese alta mientras sigue viva (después de que otro miembro ya la viera y limpiara el aviso), `applySync`/`update` reescribe la fila con nuevo `updatedAt` y vuelve a encender el aviso (reescritura anterior al cambio, pero ahora visible como aviso duplicado).
  2. `HANDOFF.md:15` vincula el preservar el aviso ajeno solo a «subir en segundo plano», sin señalar que el cambio en `FamilyActivityService.recordActivity` aplica también a todas las rutas REST.
  3. `docs/roadmap.md:19` describe el sprint 2.4 únicamente para «las recetas subidas por la sincronización», cuando la implementación cubre también despensa (`STOCK`), notas (`NOTE`) y la conservación de novedades ajenas en `recordActivity` (incluyendo REST).
- **Propuesta mínima:** Ajustar la redacción de `HANDOFF.md:15` para precisar «un alta reenviada de algo borrado» y que la regla de no dar por visto lo ajeno aplica también a REST; al actualizar `docs/roadmap.md`, reflejar el alcance real del 2.4.
- **Destino:** No impide aprobar; ajuste documental menor al cerrar la tarea o en la siguiente coordinación.

### H40 · Severidad: Baja · Parcialmente introducido por este cambio
- **Ubicación:** `backend/src/main/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityService.java:37-47`, `79`, `93-104`.
- **Escenario concreto:**
  1. Bajo `READ COMMITTED`, `recordActivity` evalúa `actorUpToDate = !isUnseen(...)` sin bloquear la fila de `family_section_activity`. Si un miembro crea una receta por REST (escritorio) en los mismos milisegundos en que otro sube una receta por `POST /sync/push` (los `push` se serializan entre sí, pero no frente a REST), ambos pueden leer el `last_activity_at` anterior, calcular `actorUpToDate = true` y avanzar su propio `last_seen_at`, dejando sin aviso persistido a quien confirme segundo respecto al cambio del primero (y, de forma preexistente, si el `now` de quien confirma segundo fuese menor, `last_activity_at` retrocedería).
  2. En el camino habitual (`actorUpToDate == true`), `recordActivity` consulta dos veces `findByFamilyIdAndSection` (`:94` y `:40`) y dos veces `findByUserIdAndFamilyIdAndSection` (`:100` y `:79`), al ser consultas derivadas distintas de `findById`.
- **Propuesta mínima:** Reutilizar las entidades leídas en `recordActivity` y, cuando se aborde el límite conocido de inserción concurrente inicial, consolidar la escritura con bloqueo o upsert monótono (`GREATEST`) antes de evaluar `actorUpToDate`.
- **Destino:** No impide aprobar; probabilidad muy baja en uso familiar y sin impacto en datos ni privacidad. Puede ir a una tarea posterior junto con el límite conocido de concurrencia inicial.

### H41 · Severidad: Baja · Introducido por este cambio
- **Ubicación:** `backend/src/test/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityControllerTest.java:84-125` y `backend/src/test/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityServiceTest.java:78-103`.
- **Escenario concreto:**
  1. El escenario central de «quien sube con novedades de otros por ver no las da por vistas» solo está cubierto con mocks en `FamilyActivityServiceTest` (y únicamente cuando ya existe fila en `user_section_last_seen`, no cuando `lastSeenRepository` devuelve `Optional.empty()` con actividad previa para comprobar que no se guarda fila). No hay prueba de integración contra PostgreSQL en `FamilyActivityControllerTest` con dos editores donde el segundo hace `/sync/push` teniendo novedades previas del primero y ambos obtienen `true` en `GET /activity`.
  2. Tampoco se prueba en integración que un `/sync/push` rechazado (`409`/`400`/`403`) no encienda el aviso ni se cubren ediciones/borrados de despensa y notas por `/sync/push` (solo altas de despensa/nota y borrados de receta/ingrediente).
- **Propuesta mínima:** Añadir en `FamilyActivityControllerTest` un caso de dos editores (`OWNER` y `ADMIN`) verificando `actorUpToDate == false` tras `/sync/push` y un caso negativo de push fallido, además del caso `Optional.empty()` con `verify(lastSeenRepository, never()).save(any())` en `FamilyActivityServiceTest`.
- **Destino:** No impide aprobar; puede añadirse antes de fusionar o en una tarea posterior.

## Validación ejecutada y no ejecutada

- **Comprobado (solo lectura sobre los artefactos de la revisión):**
  - Revisión completa de `diff-tarea.patch`, `log.txt`, `evidencia.json`, `tests.txt`, `scan.txt` y las 18 fuentes proporcionadas en `.superpowers/revision-17/fuentes/`.
  - `evidencia.json` liga el commit `cf94c8fff459f27c1b461b5db111c81b737fa13d`, la base `7839dc62d5949b859a548689db4702e594095aea` y las 5 rutas de `owned_paths` con `mvn -B -f backend/pom.xml test` (`exit_code: 0`).
  - `tests.txt` registra 292 pruebas del backend, 0 omitidas, 0 fallos y 0 errores (incluidas 6 pruebas en `FamilyActivityControllerTest`, 7 en `FamilyActivityServiceTest` y 2 en `SyncServiceTest`).
  - `scan.txt` registra 0 hallazgos en Semgrep (5 packs locales) y 3 hallazgos no verificados en TruffleHog que corresponden a los falsos positivos conocidos `example.test` fuera del alcance de esta tarea.
- **No ejecutado:**
  - Ningún comando ni prueba local por restricción de solo lectura de esta revisión.
  - Pruebas manuales con las aplicaciones reales (Android 1.4.1 / 1.5.0 / rama 2.1 y escritorio 1.4.1 / 1.5.0) contra este servidor.
  - Verificación de `/api/v1/health` tras el despliegue en producción (pendiente de la fusión en `main`).
  - iOS (fuera de ámbito por decisión del usuario).

## Revisiones pendientes

- Codex (ronda 1 de `fix-2026-12-23-aviso-novedades-sync`, ámbito técnico/persistencia/concurrencia). Por parte de Google Antigravity, ninguna pendiente en esta ronda.
