Commit: cf94c8fff459f27c1b461b5db111c81b737fa13d
Evidencia-SHA256: 05c5cd55b26813d9057e1b3b89dfa323952b26e24a540059dcc701e7d5b8f0e1
Veredicto: CAMBIOS_REQUERIDOS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `fix-2026-12-23-aviso-novedades-sync` · Ronda 1 de 3.

## 1. Hallazgos que impiden aprobar

### R37 · Alta · Una escritura REST concurrente puede hacer desaparecer novedades pendientes

**Ubicación:** `FamilyActivityService.java:37-46,93-103`, `FamilySectionActivityRepository.java:10`, `SyncService.java:273-278,336-345`.

La comprobación `actorUpToDate` y la actualización de la actividad compartida se realizan sin bloqueo exclusivo sobre la fila de actividad. Tampoco hay control optimista de versión en esa entidad.

El bloqueo de familia ordena las subidas entre sí. Las escrituras REST sobre recetas diferentes pueden seguir ejecutándose simultáneamente.

**Escenario concreto**

1. A y B están al día en recetas. Las filas de actividad y lectura ya existen.
2. A sube una receta mediante `push`. Obtiene el instante `t1` y comprueba que está al día.
3. B modifica otra receta mediante REST. Obtiene `t2 > t1`, comprueba que está al día y confirma su transacción.
4. A guarda posteriormente la actividad con `t1` y marca su propia lectura con `t1`.
5. La actividad compartida queda en `t1`. A figura al día y B tiene una lectura en `t2`.

Ambos pueden quedarse sin aviso persistente del cambio ajeno. Las dos modificaciones de recetas se han confirmado correctamente.

Este escenario es independiente de la colisión conocida de claves primarias. Puede ocurrir con todas las filas previamente creadas.

**Origen:** la posibilidad de sobrescribir actividad concurrente ya existía entre escrituras REST. El parche incorpora `push` a esa carrera y basa la nueva conservación de novedades pendientes en una lectura que puede quedar obsoleta.

**Propuesta mínima:** serializar la lectura y actualización de la actividad de cada familia y sección desde el servicio común, tanto para REST como para `push`. Obtener el instante después de adquirir el bloqueo y utilizar la misma entidad protegida para decidir si el actor estaba al día. Resolver también el caso de fila inexistente sin introducir órdenes de bloqueo incompatibles.

Añadir una prueba concurrente con dos editores, dos recetas diferentes, actividad preexistente y ambas operaciones confirmadas. Comprobar que ambos conservan el aviso ajeno.

### R38 · Media · Un reenvío combinado con el borrado repetido de una foto puede generar una novedad inexistente

**Ubicación:** `SyncService.java:333-339,364-365,409-410,1041-1048`, `RecipeEntity.java:238-239`, `RecipePhotoEntity.java:205-210`.

La detección utiliza el `updatedAt` final de la receta confirmada. Ese instante también puede cambiar como efecto secundario de operaciones sobre fotografías.

**Escenario concreto**

1. Existe una receta borrada cuya fotografía también está borrada por la cascada.
2. Otro miembro marca las recetas como vistas.
3. Llega un lote con el alta reenviada de esa receta sin versión base y el borrado de la fotografía ya borrada, también sin versión base.
4. `upsertRecipe` devuelve la receta borrada sin modificarla.
5. `photo.softDelete()` no modifica la fotografía, pero `touchRecipe()` actualiza igualmente la fecha del padre.
6. El ACK de la receta se construye después de procesar las fotografías. `anyChanged` considera reciente esa fecha y registra actividad `RECIPE`.

No hay una nueva receta, edición, cambio de contenido efectivo ni borrado nuevo que justifique el aviso.

Existe una variante equivalente con el borrado repetido de un ingrediente o paso ya eliminado y el reenvío de su receta borrada (`SyncService.java:455-460,500-505`).

**Origen:** las actualizaciones indirectas de la fecha del padre son anteriores. El falso aviso lo introduce la nueva interpretación del ACK.

**Propuesta mínima:** registrar explícitamente si cada operación admitida produjo un cambio relevante para su sección. Mantener el ACK final y la política actual de versiones. Evitar que una modificación indirecta de `updatedAt` determine por sí sola la actividad.

Añadir una prueba del lote descrito y comprobar que el estado de actividad permanece intacto.

### R39 · Alta · Un fallo de publicación posterior al commit puede convertir una subida confirmada en una respuesta de error

**Ubicación:** `FamilyActivityService.java:58-68`, `FamilyActivityRealtimePublisher.java:23-24`, `SyncService.java:336-348`.

La publicación se registra correctamente para después del commit. Sin embargo, `afterCommit()` invoca directamente `convertAndSend` sin aislar las excepciones de mensajería.

**Escenario concreto**

1. Un cliente sube una edición con `baseSyncVersion = N`.
2. PostgreSQL confirma la edición, su nueva versión y la actividad.
3. La publicación lanza una excepción de ejecución.
4. La excepción puede propagarse al llamador cuando la transacción ya está confirmada. El cliente puede recibir un error en lugar del ACK.
5. Si reintenta con la versión `N`, la comprobación de conflicto puede devolver 409 porque el servidor ya guardó `N+1`.

En un lote con varias secciones, una excepción también puede impedir que se ejecuten las publicaciones posteriores.

**Origen:** el comportamiento del publicador ya existía para REST. Este parche introduce esa dependencia en el camino de confirmación de `push`, donde el ACK es especialmente importante para la sincronización offline.

**Propuesta mínima:** aislar los fallos de mensajería dentro de cada publicación posterior al commit, registrarlos sin contenido familiar ni credenciales y preservar la respuesta confirmada. La actividad persistente permite recuperar el estado mediante consulta.

Añadir una prueba con publicador que lance una excepción, transacción real y comprobación del ACK, versión persistida y actividad.

## 2. Hallazgos que pueden tratarse posteriormente

### R40 · Media · Un alta idéntica reenviada sobre una fila viva vuelve a encender el aviso

**Ubicación:** `SyncService.java:409-439,478-488,521-529,678-686,1002-1008,1102-1109`, `RecipeEntity.java:242-264`.

Si se pierde la respuesta de un alta y el cliente vuelve a enviar exactamente los mismos datos sin versión base, las entidades vivas vuelven a ejecutar `applySync` o `update`. Esas operaciones incrementan la versión y actualizan la fecha aunque los valores sean iguales.

Si otro miembro ya había consultado la sección entre ambos envíos, volverá a recibir el aviso.

**Origen:** la política de última escritura sobre filas vivas es anterior y está documentada en `SyncService.java:1102-1106`. El aviso repetido es nuevo.

**Propuesta mínima:** precisar en la documentación que actualmente se excluyen los reenvíos de altas sobre filas borradas, no todos los reenvíos. Abordar la idempotencia de escrituras idénticas en una tarea específica, conservando el comportamiento de los reenvíos que sí contienen modificaciones legítimas.

No lo considero bloqueante por sí solo dado el alcance explícito de esta ronda y la política de sincronización existente.

### R41 · Media · Las primeras escrituras simultáneas pueden abortar una operación válida

**Ubicación:** `FamilyActivityService.java:40-46,76-81`, `V20__create_family_activity_schema.sql:1-17`.

Confirmo el límite comunicado en el encargo.

Las claves primarias son correctas:

- `family_section_activity`: `(family_id, section)`.
- `user_section_last_seen`: `(user_id, family_id, section)`.

Dos transacciones que observen simultáneamente una fila inexistente pueden intentar insertarla. Una puede fallar y provocar el rollback completo.

La segunda tabla también puede verse afectada por una primera llamada simultánea a `markSeen` desde otro dispositivo del mismo usuario.

**Origen:** anterior en REST y extendido ahora a `push`. Dos `push` de una misma familia están serializados, lo que reduce los casos posibles.

**Propuesta mínima:** inicialización atómica de las filas y actualización bajo una estrategia de concurrencia común. Conviene resolverlo junto con R37. Si queda separado, documentar la posibilidad de error transitorio y comprobar el reintento.

No he verificado el comportamiento de reintento de las aplicaciones publicadas.

### R42 · Baja · La comparación temporal depende del reloj de pared

**Ubicación:** `SyncService.java:278,336-345,364-365`.

El uso de `>=` es adecuado para aceptar cambios realizados en el mismo instante representable que `startedAt`. Los cinco tipos de ACK relevantes obtienen la fecha de entidades gestionadas por el servidor.

Sin embargo, `Instant.now()` no garantiza monotonía.

Un retroceso del reloj durante una subida puede dejar una modificación efectiva con fecha anterior al inicio. Una fila antigua con fecha adelantada puede superar el umbral sin haber cambiado.

**Origen:** dependencia nueva para decidir la actividad. El uso de fechas de servidor en las entidades es anterior.

**Propuesta mínima:** aprovechar la corrección de R38 para decidir mediante el resultado efectivo de las operaciones. Sustituir `>=` por `>` no resuelve el problema y podría omitir cambios legítimos.

## 3. Comportamientos correctos comprobados por inspección

| Caso | Resultado |
|---|---|
| Alta, edición y borrado efectivo de receta | Registra `RECIPE`. |
| Ingredientes o pasos sin receta incluida en el lote | Registra `RECIPE` mediante sus propios ACK. |
| Despensa y notas | Registran `STOCK` y `NOTE` respectivamente. |
| Varias filas modificadas de una sección | Una llamada a `recordActivity` por sección. |
| Lote con varias secciones modificadas | Cada sección se evalúa independientemente. |
| Borrado de identificador desconocido | La operación devuelve vacío y no genera actividad. |
| Alta reenviada sobre una fila borrada, aislada | Conserva la fecha anterior y normalmente no genera actividad. |
| Borrado en cascada de receta activa | El cambio del padre basta para registrar `RECIPE`. |
| Compra, menús y favoritos aislados | No registran actividad. |
| Fotografías aisladas | No registran actividad. Existe la excepción de lote mixto de R38. |
| Conflicto 409 o validación 400 durante el procesamiento | Interrumpen el método antes de registrar actividad. |
| Rollback posterior al registro | La actividad se revierte y `afterCommit` no se ejecuta. |
| Actor con novedades previas, ejecución secuencial | Conserva su última lectura. |
| Actor previamente al día, ejecución secuencial | Actualiza su lectura con el mismo instante que la actividad. |

### Permisos y aislamiento familiar

`SyncController.java:37-43` obtiene la identidad de la autenticación. `SyncService.java:268-278,538-546` exige pertenencia activa con rol `OWNER` o `ADMIN`.

Las nuevas llamadas utilizan el `familyId` autorizado y el `userId` autenticado. `FamilyActivityController.java:29-58` comprueba la pertenencia para consultar y marcar como vista una sección.

No identifico una ampliación de permisos introducida por el parche. La señal contiene únicamente la sección y utiliza el canal de la familia correspondiente.

La recepción de la señal en vivo por el propio actor queda fuera del veredicto, conforme al encargo del sprint 2.3.

### Coste

El recorrido adicional de los ACK es lineal en el tamaño del lote y utiliza cortocircuito. Hay como máximo tres registros de actividad por subida.

Con filas existentes, un actor al día puede realizar cuatro consultas explícitas de repositorio por sección modificada, además de las escrituras. Se consulta dos veces la actividad y dos veces la lectura del actor.

El coste está acotado por sección y no introduce una consulta adicional por elemento. Es razonable, aunque la corrección de R37 permite eliminar lecturas redundantes y reducir el tiempo de retención de bloqueos.

## 4. Evaluación de las pruebas

Las pruebas nuevas aportan cobertura útil. No demuestran por sí solas todos los casos solicitados.

| Evidencia | Cobertura y límites |
|---|---|
| `FamilyActivityControllerTest.java:82-108` | Comprueba altas por sección, ingredientes, pasos, borrado de ingrediente y receta, y diferenciación entre actor y otro miembro. |
| `FamilyActivityControllerTest.java:110-125` | Comprueba reenvío de alta borrada, borrado desconocido y compra sin aviso. Utiliza peticiones separadas. |
| `FamilyActivityServiceTest.java:76-103` | Comprueba con mocks la conservación de la lectura anterior y su avance cuando el actor estaba al día. |
| `SyncServiceTest.java:64-88` | Adapta la construcción del servicio. No incorpora comprobaciones nuevas de actividad. |
| `SyncControllerTest.java:163-198,603-658` | Aporta cobertura previa de cascadas y reenvíos sin resurrección. No comprueba el estado de actividad resultante. |
| `FamilyActivityRealtimePublisherTest.java:12-22` | Comprueba destino y contenido del mensaje. No demuestra el comportamiento ante rollback o fallo de publicación. |

**Pruebas prioritarias para la siguiente ronda**

1. R37 con dos editores concurrentes, operaciones REST y `push` sobre filas distintas y actividad previamente existente.
2. R38 con lote mixto de operaciones sin cambios efectivos y comprobación del aviso.
3. R39 con fallo simulado del publicador después de confirmar.
4. Lote válido de varias secciones con varias filas por sección, verificando exactamente una publicación por sección.
5. Lote con una modificación válida seguida de un 409 o 400, comprobando datos, actividad y ausencia de publicaciones.
6. Dos editores reales en integración. Uno deja novedades pendientes al otro y este último sube cambios en segundo plano.

Las ocho mutaciones comunicadas son evidencia declarada por el implementador. Los archivos proporcionados no contienen los ocho parches individuales y sus resultados, por lo que no puedo corroborarlas independientemente.

## 5. Validación ejecutada

- Comprobado el rango Git solicitado y el contenido del commit revisado.
- Comparado `diff-tarea.patch` con el diff de `backend/` del rango. Coincidencia completa por líneas.
- Verificado que los cinco archivos del backend coinciden con `owned_paths`.
- Verificado el SHA-256 de `evidencia.json`. Coincide con el encargo y el registro.
- Verificado que la evidencia identifica el commit solicitado y la ejecución Maven con código de salida 0.
- Recalculado el total de `tests.txt` sobre 41 clases de pruebas. **292 pruebas, 0 omitidas, 0 fallos y 0 errores.**
- Revisado `scan.txt`. Semgrep registra cero hallazgos. TruffleHog registra tres coincidencias no verificadas fuera del backend modificado, sin bloqueantes.
- Ejecutado `git diff --check` sobre el rango del backend, sin incidencias.
- Consultadas las colas de gobernanza con Node 24.24.0.
- Revisados los servicios, entidades, repositorios, controladores, migración de actividad y pruebas relevantes directamente en el commit indicado.

El rango contiene también cambios de coordinación en `HANDOFF.md` y `.agents/review-ledger.yaml`. Los cambios funcionales están limitados al backend.

## 6. Validación no ejecutada

- No he ejecutado Maven, compilación ni pruebas del servidor, conforme al encargo.
- No he reproducido experimentalmente las carreras de concurrencia ni los fallos de mensajería. Los escenarios anteriores proceden del análisis estático.
- No he ejecutado Semgrep, TruffleHog ni las mutaciones. He revisado la evidencia aportada.
- No he probado las aplicaciones publicadas 1.4.1 y 1.5.0 contra el servidor.
- No he revisado iOS.
- `--authorship` no pudo finalizar. El entorno de solo lectura rechazó la creación del directorio temporal con `EPERM`. No declaro esa comprobación superada.
- No he modificado archivos, realizado commits, lanzado subagentes ni consultado informes de otros revisores.

## 7. Decisión de integración

**Impiden aprobar R37, R38 y R39.** Afectan respectivamente a la conservación de novedades concurrentes, la exactitud del aviso y la entrega fiable de la confirmación de sincronización.

R40, R41 y R42 pueden gestionarse posteriormente, aunque R41 y R42 encajan directamente en las correcciones propuestas.

Recomiendo mantener la tarea sin integrar hasta disponer de las correcciones, evidencia vigente y una nueva revisión independiente. La integración despliega directamente en producción.

**Revisiones pendientes:** Codex, nueva ronda tras las correcciones. Google Antigravity, ronda 1 según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
