Commit: 6160e48fdce952b9970bdb041d9e7a8e81eb9681
Evidencia-SHA256: f1dbe6a3eeb0e6a6cd5924de2cde2684b27f6080d0e108a0e8f026473e06cecc
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-avisos-y-orden` · Sprint 2.3a · Ronda 1 de 3.

**Bloqueantes: 0.** No encuentro una regresión que impida aprobar el cambio dentro del alcance solicitado. Quedan dos casos límite funcionales, una reserva sobre la equivalencia del orden entre motores y tres observaciones de cobertura.

## 1. Hallazgos

### R170 · Media · Una visita simultánea con una escritura propia puede dejar un aviso propio persistente

**Ubicación:** `backend/src/main/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityService.java:52-56,90-92,104-107`.

**Origen:** limitación anterior del modelo de actividad que permanece con la nueva semántica de visita. El filtro del aviso en vivo no cubre este recorrido.

**Escenario concreto**

1. Una persona tiene pendiente un cambio ajeno con marca `T1`.
2. Su dispositivo comienza a subir un cambio propio.
3. `recordActivity` comprueba que todavía tiene novedades pendientes y decide correctamente conservarlas.
4. Antes de confirmar esa subida, la misma persona visita la sección desde otro dispositivo. `markLatestSeen` guarda `T1`.
5. La subida propia confirma con `T2 > T1`.
6. El cliente descarta correctamente el aviso en vivo propio. Sin embargo, la siguiente consulta de actividad devuelve novedades porque `T2 > T1`.

En ese momento, lo único posterior a lo visto es el cambio propio.

**Propuesta mínima:** añadir una prueba de integración que reproduzca esa intercalación y definir expresamente la semántica deseada cuando coinciden una visita y una subida del mismo usuario. Si se exige eliminar también este caso, habrá que coordinar ambas decisiones o conservar información adicional sobre la autoría.

**Destino:** tarea posterior. No recomiendo resolverlo bloqueando indiscriminadamente las visitas sobre la fila de actividad, porque podría reintroducir el problema que corrige R43.

### R171 · Baja · Las marcas futuras heredadas pueden ocultar actividad después de actualizar el servidor

**Ubicación:** `backend/src/main/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityService.java:47-54,104-113` y `UserSectionLastSeenRepository.java:20-23,37-42`.

**Origen:** estado posible con el servidor anterior. La nueva implementación conserva esas marcas mediante `GREATEST`.

**Escenario concreto**

El servidor anterior registra una visita a las 12:00. La última actividad de la sección es de las 11:30. Después, el reloj retrocede hasta las 11:45 y se despliega la nueva versión.

Una actividad ajena de las 11:46 supera a la actividad anterior, pero sigue siendo anterior a la marca de visita heredada de las 12:00. La consulta de novedades devuelve `false`.

La monotonía nueva se establece respecto de `last_activity_at`. No garantiza que toda marca histórica de `last_seen_at` sea inferior a esa actividad.

**Propuesta mínima:** documentar esta condición de transición y añadir una prueba con una visita heredada posterior a la última actividad. Valorar una normalización específica únicamente si existe evidencia de ese desfase en el entorno real.

**Destino:** posterior. No considero justificada una migración preventiva para este sprint.

### R172 · Baja · La equivalencia del desempate por identificador depende de la intercalación de PostgreSQL

**Ubicación:** `backend/src/main/java/org/gipsybuho/recetasfamiliares/sync/SyncIds.java:5-6`, `shopping/ShoppingListService.java:180`, `recipes/RecipeStepRepository.java:12-14` y `android/app/src/main/java/org/gipsybuho/recetasfamiliares/data/local/Daos.kt:50-54,105-109,228,358-374`.

**Origen:** reserva sobre la garantía nueva de R31.

Los identificadores generados mediante `UUID.randomUUID().toString()` tienen formato hexadecimal en minúsculas, longitud fija y guiones en posiciones fijas. Para esos identificadores, con una intercalación ordinaria que conserve el orden de dígitos y letras hexadecimales, el desempate coincide con SQLite.

Sin embargo, `SyncIds.UUID_V4_PATTERN` también admite letras mayúsculas. Las consultas de PostgreSQL ordenan identificadores de texto utilizando la intercalación configurada en la base. Room utiliza el orden de texto de SQLite.

**Escenario concreto:** dos identificadores válidos con diferencias entre mayúsculas y minúsculas pueden intercambiar su orden relativo entre una intercalación lingüística de PostgreSQL y el orden binario de SQLite.

No he comprobado la intercalación de producción ni encontrado evidencia de que los clientes revisados generen esos identificadores mixtos.

**Propuesta mínima:** comprobar la intercalación efectiva del servidor y añadir un caso compartido de UUID reales con combinaciones de dígitos y letras, incluyendo mayúsculas admitidas por el contrato. Si el producto exige equivalencia para todo identificador aceptado, fijar un criterio binario común sin modificar silenciosamente identificadores existentes.

**Destino:** posterior. El recorrido habitual de los clientes revisados queda cubierto.

### R173 · Baja · La prueba de R44 no ejercita la sentencia de visita tardía

**Ubicación:** `backend/src/test/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityControllerTest.java:272-284`.

**Origen:** prueba incorporada en esta tarea.

`aLateVisitDoesNotUndoANewerOne` ejecuta primero una visita normal y después llama directamente a `lastSeenRepository.markSeen(..., Instant.EPOCH)`.

Esto comprueba correctamente el `GREATEST` de la escritura con fecha explícita. Las visitas reales utilizan ahora `markLatestSeen`, que tiene otra sentencia SQL independiente.

**Escenario concreto:** eliminar únicamente `GREATEST` de `markLatestSeen` no queda detectado por esta prueba. Dos visitas concurrentes que hayan observado versiones distintas de la actividad podrían volver a hacer retroceder lo visto.

**Propuesta mínima:** conservar la prueba actual y añadir otra que ejercite la sentencia de visita con una marca almacenada superior a la actividad seleccionada. Como complemento, reproducir dos visitas concurrentes con transacciones independientes.

**Destino:** posterior. Ambas sentencias de producción contienen actualmente la protección correcta.

### R174 · Baja · La prueba mixta REST y sincronización no acredita por sí sola la espera de ambas operaciones en PostgreSQL

**Ubicación:** `backend/src/test/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityControllerTest.java:288-325`.

**Origen:** prueba nueva solicitada en R45.

La prueba mejora sustancialmente la anterior. Utiliza propietario y administrador, dos recetas distintas, una subida real y una modificación REST, y comprueba la persistencia y las novedades de ambos participantes.

La reserva está en la comprobación mediante `change.get(700, TimeUnit.MILLISECONDS)`.

**Escenario concreto:** un ejecutor lento, la autenticación o una espera previa pueden provocar el vencimiento sin que una de las operaciones haya alcanzado todavía el bloqueo de actividad. Después de liberar la transacción preparatoria, ambas operaciones podrían ejecutarse secuencialmente y superar todas las aserciones.

**Propuesta mínima:** reutilizar el criterio de observación de bloqueos de `SyncControllerTest.java:1313-1317`, adaptándolo para acreditar que las dos operaciones han alcanzado las esperas previstas antes de liberar la fila.

**Destino:** posterior. La prueba sí demuestra que los dos recorridos reales terminan y conservan sus efectos en la ejecución aportada.

### R175 · Baja · La prueba de visita durante una escritura puede quedar esperando indefinidamente

**Ubicación:** `backend/src/test/java/org/gipsybuho/recetasfamiliares/activity/FamilyActivityControllerTest.java:261-266`.

**Origen:** prueba nueva de R43.

`lookingWhileSomeoneSavesKeepsTheNews` utiliza `CompletableFuture.runAsync(...).join()` mientras la transacción exterior conserva el bloqueo de actividad.

**Escenario concreto:** si una modificación futura introduce una lectura bloqueante en `markLatestSeen`, la visita esperará a que confirme la transacción exterior y esta esperará a que termine la visita. El método no establece un límite propio para esa espera.

**Propuesta mínima:** sustituir la espera ilimitada por una espera acotada que haga fallar la prueba y permita liberar la transacción exterior.

**Destino:** posterior. Afecta a la capacidad de diagnóstico de una regresión futura.

## 2. Resolución de los hallazgos anteriores

| Hallazgo | Evaluación | Fundamento |
|---|---|---|
| R31 | Resuelto con reserva R172 | Desempate por identificador en las consultas de posición y en la paginación. |
| R43 | Resuelto | La visita obtiene la actividad confirmada mediante una sola sentencia. |
| R44 | Resuelto con reserva de cobertura R173 | Ambas escrituras utilizan `GREATEST`. |
| R45 | Resuelto en lo sustancial | Se ejecutan las rutas reales de REST y sincronización con los roles adecuados. Queda R174. |
| H42 | Resuelto para actividad nueva | Truncamiento a microsegundos e incremento mínimo bajo bloqueo. Queda R171 para marcas heredadas. |
| H44 | Resuelto | Integración de borrados, repeticiones y fallo del publicador durante una subida real. |

R40 permanece fuera de esta revisión por indicación expresa.

## 3. Análisis técnico

### 3.1. Actividad, visitas y READ COMMITTED

**Resultado favorable.**

En `FamilyActivityService.java:40-58` se mantiene la secuencia correcta para los escritores de una misma familia y sección.

1. Creación de la fila ausente mediante `ON CONFLICT DO NOTHING`.
2. Obtención de la fila con `PESSIMISTIC_WRITE`.
3. Cálculo de la marca temporal después del bloqueo.
4. Comparación con la actividad anterior.
5. Actualización de lo visto por el actor cuando corresponde.
6. Actualización de actividad y publicación tras confirmar.

La condición `!now.isAfter(activity.getLastActivityAt())` cubre tanto el retroceso del reloj como la igualdad de marcas. El incremento de un microsegundo es coherente con la precisión de `timestamptz` de `V20__create_family_activity_schema.sql`.

La visita de `UserSectionLastSeenRepository.java:35-46` utiliza un `INSERT ... SELECT ... ON CONFLICT DO UPDATE` sin lectura bloqueante explícita de la actividad.

| Intercalación | Resultado esperado bajo READ COMMITTED |
|---|---|
| Primera actividad todavía sin confirmar | La visita no encuentra actividad visible. La posterior confirmación deja novedades. |
| Actividad existente y actualización sin confirmar | La visita toma la versión confirmada anterior. La nueva actividad queda pendiente. |
| Actividad confirmada antes de iniciar la sentencia de visita | La visita puede incluirla como vista. |
| Dos escritores simultáneos de una misma sección | El bloqueo serializa los cambios y el segundo obtiene una marca estrictamente posterior. |
| Dos escrituras de visto que intentan guardar marcas distintas | `GREATEST` conserva la superior al resolver el conflicto. |
| Transacción de actividad revertida | No queda actividad confirmada ni corresponde publicar el aviso mediante `afterCommit`. |

El ámbito de esta garantía termina en la visibilidad de la sentencia SQL. Una pantalla podría haber descargado información antes de que comenzara la petición de marcado. Ese desfase entre presentación y confirmación de lectura pertenece al protocolo anterior y queda fuera de este cambio.

No encuentro una inversión nueva del orden de bloqueos introducida por el parche.

### 3.2. Aislamiento familiar y consultas nativas

**Resultado favorable.**

He comprobado las claves y los filtros de las consultas implicadas.

| Operación | Delimitación |
|---|---|
| Creación de actividad | `family_id`, `section` |
| Bloqueo de actividad | `familyId`, `section` |
| Escritura explícita de visto | `user_id`, `family_id`, `section` |
| Selección de la última actividad para la visita | `WHERE family_id = :familyId AND section = :section` |
| Resolución del conflicto de visto | Clave completa `user_id`, `family_id`, `section` |

La sentencia nueva selecciona la familia y sección de la propia fila filtrada. El identificador de usuario procede del contexto autenticado del controlador.

`FamilyActivityController.java:27-54` conserva la comprobación de pertenencia. El destino STOMP continúa siendo el de actividad de la familia y conserva la validación de suscripción existente en `ChatStompAuthChannelInterceptor.java:124-128,177-178`.

No encuentro una consulta nativa nueva de producción que mezcle familias.

La consulta directa por identificador en `FamilyActivityControllerTest.java:420-423` es una comprobación interna de persistencia sobre los datos creados por la prueba.

### 3.3. Orden por posición

**Resultado favorable con la reserva R172.**

La búsqueda transversal por el código de producción identifica los siguientes recorridos.

| Elemento | Servidor | Android |
|---|---|---|
| Ingredientes | `RecipeIngredientRepository.java:12-14` | `Daos.kt:50,54` |
| Pasos | `RecipeStepRepository.java:12-14` | `Daos.kt:105,109` |
| Productos activos | `ShoppingListItemRepository.java:15` | `Daos.kt:228` |
| Productos paginados | `ShoppingListService.java:180` | Orden local anterior |
| Fotos | `RecipePhotoRepository.java:15-17` | `Daos.kt:358` |
| Primera foto | `RecipePhotoService.java:122` | `Daos.kt:366` |
| Fotos agrupadas por receta | `RecipePhotoRepository.java:56` | `Daos.kt:374` |

También se han actualizado los consumidores de los métodos renombrados en `RecipeContentService`, `RecipeService`, `RecipePhotoService`, `ShoppingListService` y `SyncService`.

No encuentro otra consulta de producción del servidor o Room que continúe ordenando únicamente por posición. Tampoco he localizado en escritorio una reordenación posterior que elimine el desempate.

El orden `(position ASC, id ASC)` proporciona estabilidad para un conjunto de filas constante. La paginación por desplazamiento sigue pudiendo experimentar cambios entre peticiones si entretanto se insertan, eliminan o mueven filas. Es una limitación anterior de esa clase de paginación.

No se renumeran posiciones ni se modifican esquemas.

### 3.4. Compatibilidad del aviso en vivo

**Resultado favorable por inspección estática.**

He comprobado también el código de la etiqueta `v1.5.0`.

- Android instalado utiliza Gson en `ChatSocket.kt:220`.
- Escritorio instalado utiliza Gson en `ChatSocket.java:336-337`.
- Los DTO anteriores contienen la sección y toleran el campo adicional durante la deserialización ordinaria de Gson.
- Android nuevo declara `actorUserId: String? = null`.
- Escritorio nuevo utiliza un componente `String actorUserId` que puede recibir `null`.
- Ambos consumidores nuevos comprueban que el identificador recibido sea distinto de `null` antes de compararlo con la sesión.

| Cliente | Servidor | Comportamiento |
|---|---|---|
| Anterior | Anterior | Comportamiento existente. |
| Anterior | Nuevo | Ignora el campo adicional y conserva el comportamiento anterior. |
| Nuevo | Anterior | Recibe autor ausente y procesa el aviso como anteriormente. |
| Nuevo | Nuevo | Descarta el aviso propio y procesa el ajeno. |

El mensaje incorpora la sección y el identificador del actor. No incorpora el contenido de la receta, la nota o la despensa. El destino familiar permanece inalterado.

La publicación se mantiene después de confirmar la transacción, con aislamiento del fallo del publicador.

## 4. Evaluación de las pruebas

| Prueba | Qué acredita | Reserva |
|---|---|---|
| `FamilyActivityControllerTest.java:145-174` | Borrado de paso, despensa y nota, repetición y avisos correspondientes. | Ninguna relevante. |
| `FamilyActivityControllerTest.java:178-189` | Fallo del publicador durante una subida, respuesta satisfactoria, versión persistida y actividad del destinatario. | No prueba una conexión STOMP real. |
| `FamilyActivityControllerTest.java:257-269` | Visita durante primera actividad y actualización todavía sin confirmar. | R175. |
| `FamilyActivityControllerTest.java:274-284` | Conservación de la marca superior en la escritura explícita. | R173. |
| `FamilyActivityControllerTest.java:288-325` | REST y sincronización reales con propietario y administrador. | R174. |
| `FamilyActivityServiceTest.java:73-83` | Avance de un microsegundo cuando la marca existente supera al reloj. | Prueba unitaria, sin almacenamiento real de esa marca futura. |
| `SyncControllerTest.java:1357-1387` | Orden de ingredientes, pasos y dos páginas consecutivas de productos empatados. | UUID generados en minúsculas. |
| `SyncRepositoryRoomTest.kt:82-103` | Orden local de ingredientes, pasos, productos y fotos insertados en orden inverso. | Utiliza identificadores simplificados. |
| `RecetasViewModelTest.kt:255-274` | Aviso propio, ajeno y sin autor mediante deserialización Gson. | Sin conexión real. |
| `ChatRepositoryActivityTest.java:18-43` | Los mismos tres casos en escritorio. | Sin conexión real. |

Las pruebas de servidor y Room permiten evaluar las respectivas consultas. No constituyen una comparación directa de ambos motores con el mismo conjunto de identificadores y la configuración de producción.

## 5. Validación ejecutada

He realizado las siguientes comprobaciones en solo lectura.

- Inspección del rango Git solicitado, con 29 archivos modificados, 433 inserciones y 90 eliminaciones.
- Comparación del parche entregado con el diff de Android, servidor y escritorio mediante `git patch-id --stable`. Ambos producen `9b75e6dec3cb4de4aa4f98fd09783a8f90a09508`.
- Cálculo del SHA-256 de `evidencia.json`. Coincide con la huella solicitada y registrada.
- Comprobación del commit, base, rutas declaradas y tres perfiles de ejecución de la evidencia.
- Comprobación de diferencias entre `6160e48` y el `HEAD` local `39b6330`. Solo afectan al registro, relevo y evidencia.
- `git diff --check` del rango, sin incidencias mostradas.
- Inspección del código de actividad, repositorios, consumidores, DTO, clientes instalados de referencia, pruebas y documentación de revisiones anteriores.
- Consulta de las colas de revisión con Node `v24.24.0`. La tarea figura pendiente para Codex y Google Antigravity.
- Revisión estática acotada siguiendo `owasp-security` y `VibeSec-Skill`.

### Evidencia aportada por el implementador

Los siguientes resultados proceden de `tests.txt` y `evidencia.json`. No son ejecuciones propias.

| Módulo | Pruebas | Omitidas | Fallos o errores | Salida del perfil |
|---|---:|---:|---:|---:|
| Servidor | 301 | 0 | 0 | 0 |
| Escritorio | 178 | 1 | 0 | 0 |
| Android | 415 | 0 | 0 | 0 |
| **Total** | **894** | **1** | **0** | |

La omisión corresponde a `TokenVaultTest` de escritorio.

`scan.txt` informa de cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog en ejemplos de URI. El resultado registrado es sin bloqueantes.

La comprobación mediante 19 mutaciones y la generación del APK quedan declaradas por el implementador. No las he reproducido ni puedo confirmar independientemente cada mutación mediante los resultados agregados.

### Validación no ejecutada o incompleta

- Maven y Gradle, por instrucción expresa.
- Compilaciones y generación independiente del APK.
- Pruebas propias contra PostgreSQL o SQLite.
- Emulador, teléfono físico y clientes instalados conectados al servidor nuevo.
- Comprobación de la intercalación efectiva de PostgreSQL en producción.
- Reejecución de Semgrep, TruffleHog y auditoría OWASP completa. No se declara un PASS independiente.
- `validate-review-ledger.mjs --authorship` se intentó ejecutar, pero quedó interrumpido por `EPERM` al intentar crear un directorio temporal para comprobar los merges. No considero validada independientemente esa comprobación.
- Gate de integración, CI y despliegue.

No he modificado archivos del repositorio, creado commits, lanzado subagentes ni realizado operaciones de despliegue.

## 6. Decisión de cierre de la revisión

**Impide aprobar:** ningún hallazgo identificado dentro del alcance solicitado.

**Puede pasar a una tarea posterior:**

| Hallazgo | Severidad | Prioridad recomendada |
|---|---|---|
| R170 | Media | Reproducir la concurrencia entre visita y escritura propia antes de ampliar el protocolo de novedades. |
| R171 | Baja | Documentar y comprobar las marcas temporales heredadas. |
| R172 | Baja | Verificar intercalación y equivalencia con UUID mixtos. |
| R173 | Baja | Cubrir directamente el retroceso en `markLatestSeen`. |
| R174 | Baja | Acreditar la espera efectiva de las operaciones concurrentes. |
| R175 | Baja | Acotar la espera de la prueba de visita. |

**Revisión pendiente:** Google Antigravity, diseño y riesgo del sprint 2.3a.

Mi revisión es favorable con las reservas anteriores. La tarea H continúa sujeta a la segunda revisión independiente y a las comprobaciones de integración correspondientes. Esta respuesta no autoriza la fusión ni el despliegue.
